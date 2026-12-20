package pe.edu.unu.biblioteca.libros.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import pe.edu.unu.biblioteca.libros.repository.CategoriaRepository;
import pe.edu.unu.biblioteca.libros.repository.LibroRepository;

import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;

// Seguridad de punta a punta (RNF05) con la BD de Docker. Los tokens se firman aquí con la clave
// compartida porque ms-libros no emite tokens. El PATCH de SERVICIO descuenta y repone: BD intacta.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SeguridadIntegracionTest {

    @Value("${local.server.port}")
    int puerto;

    @Value("${jwt.secreto}")
    String secreto;

    final HttpClient http = HttpClient.newHttpClient();

    // L3: lo que registran las pruebas se borra al final (libros 1-8 y categorías 1-5 intactos)
    static final String ISBN_NUEVO = "9780596009205";
    static final String CATEGORIA_NUEVA = "Sistemas Operativos";

    @Autowired LibroRepository libroRepository;
    @Autowired CategoriaRepository categoriaRepository;

    @AfterEach
    void borrarRegistrosDePrueba() {
        libroRepository.findByIsbn(ISBN_NUEVO).ifPresent(libroRepository::delete);
        categoriaRepository.findAll().stream()
                .filter(c -> CATEGORIA_NUEVA.equals(c.getNombre()))
                .forEach(categoriaRepository::delete);
    }

    // Token con los mismos claims que emite ms-usuarios (sub y rol)
    private String token(int usuCodigo, String rol) {
        JwtEncoder encoder = new NimbusJwtEncoder(new ImmutableSecret<>(
                new SecretKeySpec(secreto.getBytes(StandardCharsets.UTF_8), "HmacSHA256")));
        Instant ahora = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("ms-usuarios")
                .issuedAt(ahora)
                .expiresAt(ahora.plus(1, ChronoUnit.HOURS))
                .subject(String.valueOf(usuCodigo))
                .claim("rol", rol)
                .build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    private HttpResponse<String> enviar(HttpRequest.Builder b, String token) throws Exception {
        if (token != null) {
            b.header("Authorization", "Bearer " + token);
        }
        return http.send(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private HttpResponse<String> get(String ruta, String token) throws Exception {
        return enviar(HttpRequest.newBuilder(URI.create("http://localhost:" + puerto + ruta)).GET(), token);
    }

    private HttpResponse<String> patchStock(int libro, String operacion, String token) throws Exception {
        return enviar(HttpRequest.newBuilder(URI.create("http://localhost:" + puerto + "/api/libros/" + libro + "/stock"))
                .header("Content-Type", "application/json")
                .method("PATCH", HttpRequest.BodyPublishers.ofString("{\"operacion\":\"" + operacion + "\"}")), token);
    }

    private HttpResponse<String> json(String metodo, String ruta, String cuerpo, String token) throws Exception {
        return enviar(HttpRequest.newBuilder(URI.create("http://localhost:" + puerto + ruta))
                .header("Content-Type", "application/json")
                .method(metodo, HttpRequest.BodyPublishers.ofString(cuerpo, StandardCharsets.UTF_8)), token);
    }

    private String libroJson(String isbn, int stockTotal) {
        return "{\"isbn\":\"" + isbn + "\",\"titulo\":\"Head First Java\",\"autor\":\"Kathy Sierra\","
                + "\"editorial\":\"O'Reilly\",\"anio\":2005,\"catCodigo\":1,\"stockTotal\":" + stockTotal
                + ",\"ubicacion\":\"EST-05-A\"}";
    }

    @Test
    void sinTokenDevuelve401() throws Exception {
        HttpResponse<String> r = get("/api/libros/1", null);
        assertThat(r.statusCode()).isEqualTo(401);
        assertThat(r.body()).contains("\"codigo\":\"NO_AUTENTICADO\"");
    }

    @Test
    void elAlumnoConsultaUnLibro() throws Exception {
        HttpResponse<String> r = get("/api/libros/1", token(2, "ALUMNO"));
        assertThat(r.statusCode()).isEqualTo(200);
        assertThat(r.body()).contains("\"isbn\":\"9786071503145\"");
    }

    @Test
    void elAlumnoNoModificaElStock() throws Exception {
        HttpResponse<String> r = patchStock(5, "DESCONTAR", token(2, "ALUMNO"));
        assertThat(r.statusCode()).isEqualTo(403);
        assertThat(r.body()).contains("\"codigo\":\"ACCESO_DENEGADO\"");
    }

    @Test
    void elBibliotecarioNoModificaElStock() throws Exception {
        HttpResponse<String> r = patchStock(5, "DESCONTAR", token(1, "BIBLIOTECARIO"));
        assertThat(r.statusCode()).isEqualTo(403);
        assertThat(r.body()).contains("\"codigo\":\"ACCESO_DENEGADO\"");
    }

    @Test
    void elServicioDescuentaYRepone() throws Exception {   // libro 5: 3 -> 2 -> 3
        String servicio = token(0, "SERVICIO");

        HttpResponse<String> descuento = patchStock(5, "DESCONTAR", servicio);
        assertThat(descuento.statusCode()).isEqualTo(200);
        assertThat(descuento.body()).contains("\"stockDisponible\":2");

        HttpResponse<String> reposicion = patchStock(5, "REPONER", servicio);
        assertThat(reposicion.statusCode()).isEqualTo(200);
        assertThat(reposicion.body()).contains("\"stockDisponible\":3");
    }

    // ---------- L3: catálogo y gestión ----------

    @Test
    void elAlumnoBuscaEnElCatalogo() throws Exception {
        HttpResponse<String> r = get("/api/libros?q=clean", token(2, "ALUMNO"));
        assertThat(r.statusCode()).isEqualTo(200);
        assertThat(r.body()).contains("\"totalElementos\":2").contains("\"disponibles\":\"1 de 3\"");
    }

    @Test
    void elAlumnoNoRegistraLibros() throws Exception {
        HttpResponse<String> r = json("POST", "/api/libros", libroJson(ISBN_NUEVO, 2), token(2, "ALUMNO"));
        assertThat(r.statusCode()).isEqualTo(403);
        assertThat(r.body()).contains("\"codigo\":\"ACCESO_DENEGADO\"");
        assertThat(libroRepository.findByIsbn(ISBN_NUEVO)).isEmpty();
    }

    @Test
    void elBibliotecarioRegistraUnLibro() throws Exception {
        HttpResponse<String> r = json("POST", "/api/libros", libroJson(ISBN_NUEVO, 2), token(1, "BIBLIOTECARIO"));
        assertThat(r.statusCode()).isEqualTo(201);
        assertThat(r.body()).contains("\"isbn\":\"" + ISBN_NUEVO + "\"")
                .contains("\"stockDisponible\":2").contains("\"estado\":true");
        assertThat(libroRepository.findByIsbn(ISBN_NUEVO)).isPresent();
    }

    @Test
    void elBibliotecarioNoDaDeBajaUnLibroConPrestados() throws Exception {   // libro 1: 2 prestados
        HttpResponse<String> r = json("PATCH", "/api/libros/1/estado", "{\"activo\":false}", token(1, "BIBLIOTECARIO"));
        assertThat(r.statusCode()).isEqualTo(409);
        assertThat(r.body()).contains("\"codigo\":\"RN08\"");
        assertThat(libroRepository.findById(1).orElseThrow().getEstado()).isTrue();
    }

    @Test
    void elBibliotecarioNoReduceElTotalPorDebajoDeLosPrestados() throws Exception {
        String libro1 = "{\"isbn\":\"9786071503145\",\"titulo\":\"Ingeniería del software\","
                + "\"autor\":\"Roger S. Pressman\",\"editorial\":\"McGraw-Hill\",\"anio\":2010,"
                + "\"catCodigo\":1,\"stockTotal\":1,\"ubicacion\":\"EST-01-A\"}";
        HttpResponse<String> r = json("PUT", "/api/libros/1", libro1, token(1, "BIBLIOTECARIO"));
        assertThat(r.statusCode()).isEqualTo(409);
        assertThat(r.body()).contains("\"codigo\":\"RN08\"");
        assertThat(libroRepository.findById(1).orElseThrow().getStockTotal()).isEqualTo((short) 3);
    }

    @Test
    void elBibliotecarioRegistraCategoriasSinDuplicados() throws Exception {
        String bibliotecario = token(1, "BIBLIOTECARIO");

        HttpResponse<String> nueva = json("POST", "/api/categorias",
                "{\"nombre\":\"" + CATEGORIA_NUEVA + "\"}", bibliotecario);
        assertThat(nueva.statusCode()).isEqualTo(201);
        assertThat(nueva.body()).contains("\"nombre\":\"" + CATEGORIA_NUEVA + "\"");

        // La BD no distingue mayúsculas ni tildes: choca con "Programación"
        HttpResponse<String> duplicada = json("POST", "/api/categorias", "{\"nombre\":\"PROGRAMACION\"}", bibliotecario);
        assertThat(duplicada.statusCode()).isEqualTo(409);
        assertThat(duplicada.body()).contains("\"codigo\":\"CATEGORIA_DUPLICADA\"");
    }
}
