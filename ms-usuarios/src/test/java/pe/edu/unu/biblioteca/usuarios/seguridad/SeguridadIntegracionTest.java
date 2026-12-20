package pe.edu.unu.biblioteca.usuarios.seguridad;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import pe.edu.unu.biblioteca.usuarios.repository.UsuarioRepository;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

// Prueba de punta a punta con el servidor real y la BD de Docker.
// No cambia contraseñas y borra el usuario que registra (deja la BD como estaba).
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SeguridadIntegracionTest {

    static final Pattern TOKEN = Pattern.compile("\"token\":\"([^\"]+)\"");
    static final Pattern PASSWORD_INICIAL = Pattern.compile("\"passwordInicial\":\"([^\"]+)\"");
    static final String CODIGO_PRUEBA = "2026000099";

    @Value("${local.server.port}")
    int puerto;

    @Autowired UsuarioRepository usuarioRepository;

    final HttpClient http = HttpClient.newHttpClient();

    @AfterEach
    void borrarUsuarioDePrueba() {
        usuarioRepository.findByCodigoUniversitario(CODIGO_PRUEBA).ifPresent(usuarioRepository::delete);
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
        HttpRequest req = HttpRequest.newBuilder(URI.create("http://localhost:" + puerto + ruta))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + token)
                .POST(HttpRequest.BodyPublishers.ofString(cuerpo))
                .build();
        return http.send(req, HttpResponse.BodyHandlers.ofString());
    }

    private static String lector(String codigo, String dni, String correo) {
        return "{\"codigoUniversitario\":\"" + codigo + "\",\"dni\":\"" + dni + "\",\"nombres\":\"Prueba\","
                + "\"apellidos\":\"Extremo A Extremo\",\"correo\":\"" + correo + "\",\"tipo\":\"ALUMNO\"}";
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

    // ---------- CU-05: gestión de lectores ----------

    @Test
    void bibliotecarioRegistraLectorQueIngresaConSuContrasenaInicial() throws Exception {
        String rosa = token("rosa.vela@gmail.com");

        HttpResponse<String> creado = post("/api/usuarios", rosa, lector(CODIGO_PRUEBA, "79999999", "prueba.e2e@gmail.com"));
        assertThat(creado.statusCode()).isEqualTo(201);
        Matcher m = PASSWORD_INICIAL.matcher(creado.body());
        assertThat(m.find()).isTrue();

        HttpResponse<String> ingreso = login("prueba.e2e@gmail.com", m.group(1));
        assertThat(ingreso.statusCode()).isEqualTo(200);
        assertThat(ingreso.body()).contains("\"debeCambiarPassword\":true");

        // Mismo DNI con otro código y otro correo -> 409 indicando el dato repetido
        HttpResponse<String> duplicado = post("/api/usuarios", rosa, lector("2026000098", "79999999", "otra.e2e@gmail.com"));
        assertThat(duplicado.statusCode()).isEqualTo(409);
        assertThat(duplicado.body()).contains("\"codigo\":\"DNI_DUPLICADO\"");
    }

    @Test
    void alumnoNoPuedeRegistrarNiListar() throws Exception {
        String ana = token("ana.rios@gmail.com");

        HttpResponse<String> registro = post("/api/usuarios", ana, lector(CODIGO_PRUEBA, "79999999", "prueba.e2e@gmail.com"));
        assertThat(registro.statusCode()).isEqualTo(403);

        assertThat(get("/api/usuarios?tipo=ALUMNO", ana).statusCode()).isEqualTo(403);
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

    // ---------- P4: bibliotecarios y restablecer contraseña ----------

    static final Pattern PASSWORD_TEMPORAL = Pattern.compile("\"passwordTemporal\":\"([^\"]+)\"");

    @Test
    void p4_listarBibliotecarios() throws Exception {
        HttpResponse<String> r = get("/api/usuarios?tipo=BIBLIOTECARIO", token("rosa.vela@gmail.com"));

        assertThat(r.statusCode()).isEqualTo(200);
        assertThat(r.body()).contains("\"usuCodigo\":1").contains("\"tipo\":\"BIBLIOTECARIO\"").doesNotContain("\"tipo\":\"ALUMNO\"");
    }

    // Solo usa el usuario de prueba (se borra en @AfterEach): la BD queda como estaba
    @Test
    void p4_restablecerDesbloqueaYPermiteIngresarConLaTemporal() throws Exception {
        String rosa = token("rosa.vela@gmail.com");
        HttpResponse<String> creado = post("/api/usuarios", rosa, lector(CODIGO_PRUEBA, "79999999", "prueba.e2e@gmail.com"));
        assertThat(creado.statusCode()).isEqualTo(201);
        String id = creado.body().replaceAll("(?s).*\"usuCodigo\":(\\d+).*", "$1");

        for (int i = 0; i < 5; i++) {   // seguridad.max-intentos = 5
            login("prueba.e2e@gmail.com", "Incorrecta1");
        }
        assertThat(login("prueba.e2e@gmail.com", "Incorrecta1").body()).contains("\"codigo\":\"CUENTA_BLOQUEADA\"");

        HttpResponse<String> r = post("/api/usuarios/" + id + "/restablecer-password", rosa, "");
        assertThat(r.statusCode()).isEqualTo(200);
        assertThat(r.body()).contains("\"usuCodigo\":" + id).contains("\"cuentaDesbloqueada\":true");
        Matcher m = PASSWORD_TEMPORAL.matcher(r.body());
        assertThat(m.find()).isTrue();

        HttpResponse<String> ingreso = login("prueba.e2e@gmail.com", m.group(1));
        assertThat(ingreso.statusCode()).isEqualTo(200);
        assertThat(ingreso.body()).contains("\"debeCambiarPassword\":true");
    }

    @Test
    void p4_restablecerLaPropiaDa409YUnAlumnoNoPuedeRestablecer() throws Exception {
        HttpResponse<String> propia = post("/api/usuarios/1/restablecer-password", token("rosa.vela@gmail.com"), "");
        assertThat(propia.statusCode()).isEqualTo(409);
        assertThat(propia.body()).contains("\"codigo\":\"USAR_CAMBIAR_PASSWORD\"");

        HttpResponse<String> alumno = post("/api/usuarios/1/restablecer-password", token("ana.rios@gmail.com"), "");
        assertThat(alumno.statusCode()).isEqualTo(403);
    }

    @Test
    void p4_restablecerUnInactivoDa409() throws Exception {
        HttpResponse<String> r = post("/api/usuarios/8/restablecer-password", token("rosa.vela@gmail.com"), "");   // Pedro, inactivo

        assertThat(r.statusCode()).isEqualTo(409);
        assertThat(r.body()).contains("\"codigo\":\"USUARIO_INACTIVO\"");
    }
}
