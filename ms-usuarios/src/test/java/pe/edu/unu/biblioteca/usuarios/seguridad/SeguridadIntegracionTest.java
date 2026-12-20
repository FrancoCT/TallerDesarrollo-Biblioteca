package pe.edu.unu.biblioteca.usuarios.seguridad;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import pe.edu.unu.biblioteca.usuarios.entity.Verificacion;
import pe.edu.unu.biblioteca.usuarios.repository.UsuarioRepository;
import pe.edu.unu.biblioteca.usuarios.repository.VerificacionRepository;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

// Prueba de punta a punta con el servidor real y la BD de Docker.
// No cambia contraseñas de los usuarios de prueba y borra la cuenta que se registra (deja la BD como estaba).
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SeguridadIntegracionTest {

    static final Pattern TOKEN = Pattern.compile("\"token\":\"([^\"]+)\"");
    // Diego Flores, del padrón (V2) y sin cuenta. El test lo registra y lo borra al terminar.
    static final String CODIGO_PRUEBA = "2026000102";
    static final String DNI_PRUEBA = "71000102";
    static final String CORREO_PRUEBA = "diego.flores@unu.edu.pe";
    static final String CODIGO_CORREO = "135790";

    @Value("${local.server.port}")
    int puerto;

    @Autowired UsuarioRepository usuarioRepository;
    @Autowired VerificacionRepository verificacionRepository;
    @Autowired PasswordEncoder passwordEncoder;

    final HttpClient http = HttpClient.newHttpClient();

    // Marco Quispe: bibliotecario del padrón de personal (V3) sin cuenta
    static final String CODIGO_MARCO = "2015000105";

    @AfterEach
    void borrarUsuarioDePrueba() {
        usuarioRepository.findByCodigoUniversitario(CODIGO_PRUEBA).ifPresent(usuarioRepository::delete);
        usuarioRepository.findByCodigoUniversitario(CODIGO_MARCO).ifPresent(usuarioRepository::delete);
    }

    private HttpResponse<String> login(String correo, String password) throws IOException, InterruptedException {
        String cuerpo = "{\"correo\":\"" + correo + "\",\"password\":\"" + password + "\"}";
        HttpRequest req = HttpRequest.newBuilder(URI.create("http://localhost:" + puerto + "/api/auth/login"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(cuerpo))
                .build();
        return http.send(req, HttpResponse.BodyHandlers.ofString());
    }

    private String token(String correo) throws IOException, InterruptedException {
        HttpResponse<String> r = login(correo, "Clave2026");
        assertThat(r.statusCode()).isEqualTo(200);
        Matcher m = TOKEN.matcher(r.body());
        assertThat(m.find()).isTrue();
        return m.group(1);
    }

    private HttpResponse<String> get(String ruta, String token) throws IOException, InterruptedException {
        HttpRequest.Builder req = HttpRequest.newBuilder(URI.create("http://localhost:" + puerto + ruta)).GET();
        if (token != null) {
            req.header("Authorization", "Bearer " + token);
        }
        return http.send(req.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> post(String ruta, String token, String cuerpo) throws IOException, InterruptedException {
        HttpRequest.Builder req = HttpRequest.newBuilder(URI.create("http://localhost:" + puerto + ruta))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(cuerpo));
        if (token != null) {
            req.header("Authorization", "Bearer " + token);
        }
        return http.send(req.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void bibliotecarioConsultaPorCodigo() throws Exception {
        String rosa = token("rosa.vela@gmail.com");

        HttpResponse<String> r = get("/api/usuarios/codigo/2021000002", rosa);

        assertThat(r.statusCode()).isEqualTo(200);
        assertThat(r.body()).contains("\"usuCodigo\":2").doesNotContain("password");
    }

    @Test
    void alumnoSoloVeSusPropiosDatos() throws Exception {
        String ana = token("ana.rios@gmail.com");

        assertThat(get("/api/usuarios/2", ana).statusCode()).isEqualTo(200);

        HttpResponse<String> ajeno = get("/api/usuarios/4", ana);
        assertThat(ajeno.statusCode()).isEqualTo(403);
        assertThat(ajeno.body()).contains("\"codigo\":\"ACCESO_AJENO\"");

        HttpResponse<String> porCodigo = get("/api/usuarios/codigo/2021000002", ana);
        assertThat(porCodigo.statusCode()).isEqualTo(403);
        assertThat(porCodigo.body()).contains("\"codigo\":\"ACCESO_DENEGADO\"");
    }

    @Test
    void sinTokenOTokenAlteradoDa401() throws Exception {
        HttpResponse<String> sinToken = get("/api/usuarios/2", null);
        assertThat(sinToken.statusCode()).isEqualTo(401);
        assertThat(sinToken.body()).contains("\"codigo\":\"NO_AUTENTICADO\"");

        String alterado = token("ana.rios@gmail.com") + "x";
        HttpResponse<String> r = get("/api/usuarios/2", alterado);
        assertThat(r.statusCode()).isEqualTo(401);
        assertThat(r.body()).contains("\"codigo\":\"NO_AUTENTICADO\"");
    }

    @Test
    void primerIngresoIndicaCambioDePassword() throws Exception {
        HttpResponse<String> r = login("elena.cruz@unu.edu.pe", "Clave2026");

        assertThat(r.statusCode()).isEqualTo(200);
        assertThat(r.body()).contains("\"debeCambiarPassword\":true");
    }

    @Test
    void usuarioInactivoDa403() throws Exception {
        HttpResponse<String> r = login("pedro.gomez@hotmail.com", "Clave2026");

        assertThat(r.statusCode()).isEqualTo(403);
        assertThat(r.body()).contains("\"codigo\":\"CUENTA_DESACTIVADA\"");
    }

    @Test
    void passwordIncorrectaDa401YLuegoLoginCorrectoReinicia() throws Exception {
        HttpResponse<String> fallido = login("jorge.ruiz@gmail.com", "Incorrecta1");
        assertThat(fallido.statusCode()).isEqualTo(401);
        assertThat(fallido.body()).contains("Correo o contraseña incorrectos");

        // El login correcto deja sus intentos en 0
        assertThat(login("jorge.ruiz@gmail.com", "Clave2026").statusCode()).isEqualTo(200);
    }

    // ---------- Fase 3: autorregistro validado contra el padrón ----------
    // El test hace de estudiante que lee su correo: reemplaza el hash del código por uno conocido.

    private void codigoConocido(String codigoUniversitario) {
        Integer id = usuarioRepository.findByCodigoUniversitario(codigoUniversitario).orElseThrow().getCodigo();
        Verificacion v = verificacionRepository.findById(id).orElseThrow();
        v.setCodigoHash(passwordEncoder.encode(CODIGO_CORREO));
        verificacionRepository.save(v);
    }

    private static String registro(String codigo, String dni) {
        return "{\"codigoUniversitario\":\"" + codigo + "\",\"dni\":\"" + dni + "\",\"password\":\"MiClave2026\"}";
    }

    @Test
    void alumnoDelPadronSeRegistraVerificaEIngresa() throws Exception {
        HttpResponse<String> reg = post("/api/auth/registro", null, registro(CODIGO_PRUEBA, DNI_PRUEBA));
        assertThat(reg.statusCode()).isEqualTo(201);
        assertThat(reg.body()).contains("\"correo\":\"di***@unu.edu.pe\"");

        // Sin verificar no hay sesión, aunque la contraseña sea correcta
        HttpResponse<String> antes = login(CORREO_PRUEBA, "MiClave2026");
        assertThat(antes.statusCode()).isEqualTo(403);
        assertThat(antes.body()).contains("\"codigo\":\"CUENTA_NO_VERIFICADA\"");

        codigoConocido(CODIGO_PRUEBA);
        HttpResponse<String> malo = post("/api/auth/verificar", null,
                "{\"codigoUniversitario\":\"" + CODIGO_PRUEBA + "\",\"codigo\":\"000000\"}");
        assertThat(malo.statusCode()).isEqualTo(400);
        assertThat(malo.body()).contains("\"codigo\":\"CODIGO_INCORRECTO\"").contains("4 intento");

        HttpResponse<String> ok = post("/api/auth/verificar", null,
                "{\"codigoUniversitario\":\"" + CODIGO_PRUEBA + "\",\"codigo\":\"" + CODIGO_CORREO + "\"}");
        assertThat(ok.statusCode()).isEqualTo(200);
        assertThat(ok.body()).contains("\"token\"").contains("\"rol\":\"ALUMNO\"")
                .contains("\"debeCambiarPassword\":false");

        // Ya verificada: ingresa con su correo institucional y no puede registrarse otra vez
        assertThat(login(CORREO_PRUEBA, "MiClave2026").statusCode()).isEqualTo(200);
        HttpResponse<String> otraVez = post("/api/auth/registro", null, registro(CODIGO_PRUEBA, DNI_PRUEBA));
        assertThat(otraVez.statusCode()).isEqualTo(409);
        assertThat(otraVez.body()).contains("\"codigo\":\"YA_REGISTRADO\"");
    }

    @Test
    void quienNoFiguraONoEstaVigenteNoPuedeRegistrarse() throws Exception {
        HttpResponse<String> dniAjeno = post("/api/auth/registro", null, registro(CODIGO_PRUEBA, "70000002"));
        assertThat(dniAjeno.statusCode()).isEqualTo(409);
        assertThat(dniAjeno.body()).contains("\"codigo\":\"NO_FIGURA_EN_PADRON\"");

        HttpResponse<String> egresado = post("/api/auth/registro", null, registro("2018000104", "71000104"));
        assertThat(egresado.statusCode()).isEqualTo(409);
        assertThat(egresado.body()).contains("\"codigo\":\"NO_VIGENTE\"");

        HttpResponse<String> mal = post("/api/auth/registro", null,
                "{\"codigoUniversitario\":\"12\",\"dni\":\"x\",\"password\":\"corta\"}");
        assertThat(mal.statusCode()).isEqualTo(400);
        assertThat(usuarioRepository.findByCodigoUniversitario("2018000104")).isEmpty();
    }

    @Test
    void recuperarContrasenaConCodigoDelCorreo() throws Exception {
        post("/api/auth/registro", null, registro(CODIGO_PRUEBA, DNI_PRUEBA));
        codigoConocido(CODIGO_PRUEBA);
        post("/api/auth/verificar", null, "{\"codigoUniversitario\":\"" + CODIGO_PRUEBA + "\",\"codigo\":\"" + CODIGO_CORREO + "\"}");

        // Responde igual exista o no el correo
        assertThat(post("/api/auth/recuperar", null, "{\"correo\":\"nadie@unu.edu.pe\"}").statusCode()).isEqualTo(202);
        assertThat(post("/api/auth/recuperar", null, "{\"correo\":\"" + CORREO_PRUEBA + "\"}").statusCode()).isEqualTo(202);

        codigoConocido(CODIGO_PRUEBA);
        HttpResponse<String> r = post("/api/auth/restablecer", null, "{\"correo\":\"" + CORREO_PRUEBA
                + "\",\"codigo\":\"" + CODIGO_CORREO + "\",\"passwordNueva\":\"Nueva2026x\"}");
        assertThat(r.statusCode()).isEqualTo(204);
        assertThat(login(CORREO_PRUEBA, "MiClave2026").statusCode()).isEqualTo(401);
        assertThat(login(CORREO_PRUEBA, "Nueva2026x").statusCode()).isEqualTo(200);
    }

    @Test
    void docenteDelPadronDePersonalSeRegistraYBibliotecarioNo() throws Exception {
        HttpResponse<String> marco = post("/api/auth/registro", null, registro(CODIGO_MARCO, "71000105"));
        assertThat(marco.statusCode()).isEqualTo(409);
        assertThat(marco.body()).contains("\"codigo\":\"SOLO_LECTORES\"");

        HttpResponse<String> exDocente = post("/api/auth/registro", null, registro("2012000107", "71000107"));
        assertThat(exDocente.statusCode()).isEqualTo(409);
        assertThat(exDocente.body()).contains("\"codigo\":\"NO_VIGENTE\"");
    }

    // ---------- Alta de bibliotecarios: lo hace otro bibliotecario; la contraseña la crea el dueño ----------

    @Test
    void bibliotecarioDaDeAltaAOtroQueActivaSuCuentaConElCodigo() throws Exception {
        String rosa = token("rosa.vela@gmail.com");

        HttpResponse<String> alta = post("/api/usuarios/bibliotecarios", rosa, "{\"codigo\":\"" + CODIGO_MARCO + "\"}");
        assertThat(alta.statusCode()).isEqualTo(201);
        assertThat(alta.body()).contains("\"correo\":\"ma***@unu.edu.pe\"").contains("\"minutosVigencia\":1440");

        codigoConocido(CODIGO_MARCO);
        HttpResponse<String> activa = post("/api/auth/activar", null, "{\"codigoUniversitario\":\"" + CODIGO_MARCO
                + "\",\"codigo\":\"" + CODIGO_CORREO + "\",\"password\":\"Marco2026x\"}");
        assertThat(activa.statusCode()).isEqualTo(200);
        assertThat(activa.body()).contains("\"rol\":\"BIBLIOTECARIO\"");
        assertThat(login("marco.quispe@unu.edu.pe", "Marco2026x").statusCode()).isEqualTo(200);

        HttpResponse<String> otraVez = post("/api/usuarios/bibliotecarios", rosa, "{\"codigo\":\"" + CODIGO_MARCO + "\"}");
        assertThat(otraVez.statusCode()).isEqualTo(409);
        assertThat(otraVez.body()).contains("\"codigo\":\"YA_REGISTRADO\"");
    }

    @Test
    void soloUnBibliotecarioPuedeDarDeAltaYSoloAQuienFiguraComoBibliotecario() throws Exception {
        HttpResponse<String> alumno = post("/api/usuarios/bibliotecarios", token("ana.rios@gmail.com"), "{\"codigo\":\"" + CODIGO_MARCO + "\"}");
        assertThat(alumno.statusCode()).isEqualTo(403);

        HttpResponse<String> docente = post("/api/usuarios/bibliotecarios", token("rosa.vela@gmail.com"), "{\"codigo\":\"2019000103\"}");
        assertThat(docente.statusCode()).isEqualTo(409);
        assertThat(docente.body()).contains("\"codigo\":\"NO_FIGURA_EN_PADRON\"");
        assertThat(usuarioRepository.findByCodigoUniversitario(CODIGO_MARCO)).isEmpty();
    }

    // ---------- CU-05: el bibliotecario no crea cuentas de lectores; busca y activa/desactiva ----------

    @Test
    void alumnoNoPuedeListar() throws Exception {
        assertThat(get("/api/usuarios?tipo=ALUMNO", token("ana.rios@gmail.com")).statusCode()).isEqualTo(403);
    }

    @Test
    void bibliotecarioListaYBuscaLectores() throws Exception {
        String rosa = token("rosa.vela@gmail.com");

        HttpResponse<String> alumnos = get("/api/usuarios?tipo=ALUMNO", rosa);
        assertThat(alumnos.statusCode()).isEqualTo(200);
        assertThat(Pattern.compile("\"usuCodigo\":").matcher(alumnos.body()).results().count()).isEqualTo(5);

        HttpResponse<String> busqueda = get("/api/usuarios?q=rios", rosa);
        assertThat(busqueda.statusCode()).isEqualTo(200);
        assertThat(busqueda.body()).contains("\"usuCodigo\":2");
    }

    // ---------- P4: bibliotecarios ----------

    @Test
    void p4_listarBibliotecarios() throws Exception {
        HttpResponse<String> r = get("/api/usuarios?tipo=BIBLIOTECARIO", token("rosa.vela@gmail.com"));

        assertThat(r.statusCode()).isEqualTo(200);
        assertThat(r.body()).contains("\"usuCodigo\":1").contains("\"tipo\":\"BIBLIOTECARIO\"").doesNotContain("\"tipo\":\"ALUMNO\"");
    }
}
