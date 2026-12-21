package pe.edu.unu.biblioteca.gateway;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

// Gateway de verdad (puerto aleatorio) delante de 4 servidores HTTP pequeños que hacen de microservicios.
// Así se prueba el enrutamiento, la X-API-KEY y la agregación sin levantar Docker.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "gateway.tiempo-espera=1s")
class ApiGatewayTest {

    // Lo que responde cada servicio falso: ruta -> (estado, cuerpo). Estado 0 = se cae (cierra la conexión)
    static final Map<String, Object[]> RESPUESTAS = new ConcurrentHashMap<>();
    static final List<String> RECIBIDAS = new CopyOnWriteArrayList<>();
    static final List<String> CABECERAS = new CopyOnWriteArrayList<>();
    static final List<HttpServer> SERVIDORES = new CopyOnWriteArrayList<>();

    @DynamicPropertySource
    static void servicios(DynamicPropertyRegistry registro) throws IOException {
        String usuarios = servidor("usuarios");
        registro.add("servicios.usuarios", () -> usuarios);
        String prestamos = servidor("prestamos");
        registro.add("servicios.prestamos", () -> prestamos);
        String libros = servidor("libros");
        registro.add("servicios.libros", () -> libros);
        String notificaciones = servidor("notificaciones");
        registro.add("servicios.notificaciones", () -> notificaciones);
    }

    static String servidor(String nombre) throws IOException {
        HttpServer s = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        s.createContext("/", ex -> responder(nombre, ex));
        s.start();
        SERVIDORES.add(s);
        return "http://127.0.0.1:" + s.getAddress().getPort();
    }

    static void responder(String nombre, HttpExchange ex) throws IOException {
        String ruta = ex.getRequestURI().getPath();
        RECIBIDAS.add(nombre + " " + ruta + " auth=" + ex.getRequestHeaders().getFirst("Authorization"));
        if (ex.getRequestHeaders().containsKey("X-User-Id")) {
            CABECERAS.add("X-User-Id=" + ex.getRequestHeaders().getFirst("X-User-Id") + " X-User-Role=" + ex.getRequestHeaders().getFirst("X-User-Role"));
        }
        Object[] r = RESPUESTAS.getOrDefault(nombre + " " + ruta, new Object[]{200, "{\"servicio\":\"" + nombre + "\"}"});
        if ((int) r[0] == 0) {   // simula el servicio caído: corta la conexión sin responder
            ex.close();
            return;
        }
        byte[] cuerpo = ((String) r[1]).getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "application/json");
        ex.sendResponseHeaders((int) r[0], cuerpo.length);
        ex.getResponseBody().write(cuerpo);
        ex.close();
    }

    @AfterAll
    static void apagar() {
        SERVIDORES.forEach(s -> s.stop(0));
    }

    @Value("${local.server.port}")
    int puerto;

    WebTestClient cliente;
    final String luis = "Bearer " + TokensPrueba.token("3", "DOCENTE");

    @BeforeEach
    void preparar() {
        RESPUESTAS.clear();
        RECIBIDAS.clear();
        CABECERAS.clear();
        cliente = WebTestClient.bindToServer().baseUrl("http://localhost:" + puerto).build();
    }

    // ---------- X-API-KEY en ms-usuarios ----------

    @Test
    void sinApiKeyLaRutaDeUsuariosResponde403YNoLlegaAlServicio() {
        cliente.get().uri("/api/usuarios/3").exchange()
                .expectStatus().isForbidden()
                .expectBody().jsonPath("$.mensaje").isEqualTo("Falta la cabecera X-API-KEY o no es válida");
        assertThat(RECIBIDAS).isEmpty();
    }

    @Test
    void conApiKeyEquivocadaTambienResponde403() {
        cliente.post().uri("/api/auth/login").header("X-API-KEY", "otra").exchange()
                .expectStatus().isForbidden();
        assertThat(RECIBIDAS).isEmpty();
    }

    @Test
    void conApiKeyEnrutaAMsUsuariosYReenviaElToken() {
        cliente.get().uri("/api/usuarios/3").header("X-API-KEY", "clave2026").header("Authorization", luis)
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.servicio").isEqualTo("usuarios");
        assertThat(RECIBIDAS).containsExactly("usuarios /api/usuarios/3 auth=" + luis);
    }

    @Test
    void sinApiKeyPrestamosLibrosYCategoriasTambienResponden403() {   // paso 2.2: aunque lleven un JWT válido
        for (String ruta : List.of("/api/prestamos/usuario/3", "/api/libros?q=clean", "/api/categorias")) {
            cliente.get().uri(ruta).header("Authorization", luis).exchange()
                    .expectStatus().isForbidden()
                    .expectBody().jsonPath("$.mensaje").isEqualTo("Falta la cabecera X-API-KEY o no es válida");
        }
        assertThat(RECIBIDAS).isEmpty();
    }

    // ---------- Enrutamiento de los demás ----------

    @Test
    void enrutaPrestamosLibrosYCategorias() {
        cliente.get().uri("/api/prestamos/usuario/3").header("X-API-KEY", "clave2026").header("Authorization", luis).exchange()
                .expectStatus().isOk().expectBody().jsonPath("$.servicio").isEqualTo("prestamos");
        cliente.get().uri("/api/libros?q=clean").header("X-API-KEY", "clave2026").header("Authorization", luis).exchange()
                .expectStatus().isOk().expectBody().jsonPath("$.servicio").isEqualTo("libros");
        cliente.get().uri("/api/categorias").header("X-API-KEY", "clave2026").header("Authorization", luis).exchange()
                .expectStatus().isOk().expectBody().jsonPath("$.servicio").isEqualTo("libros");
    }

    @Test
    void laSaludDeNotificacionesVaASuActuator() {
        cliente.get().uri("/api/notificaciones/salud").exchange().expectStatus().isOk();
        assertThat(RECIBIDAS).containsExactly("notificaciones /actuator/health auth=null");
    }

    @Test
    void unaRutaDesconocidaDa404() {
        cliente.get().uri("/api/otra-cosa").header("Authorization", luis).exchange().expectStatus().isNotFound();
    }

    // ---------- Endpoint agregado y degradación elegante ----------

    @Test
    void perfilCompletoJuntaUsuarioYPrestamos() {
        RESPUESTAS.put("usuarios /api/usuarios/3", new Object[]{200, "{\"usuCodigo\":3,\"nombres\":\"Luis\"}"});
        RESPUESTAS.put("prestamos /api/prestamos/usuario/3", new Object[]{200, "{\"activos\":[]}"});

        cliente.get().uri("/api/gateway/usuarios/3/perfil-completo")
                .header("X-API-KEY", "clave2026").header("Authorization", luis).exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.usuario.nombres").isEqualTo("Luis")
                .jsonPath("$.prestamos.activos").isArray()
                .jsonPath("$.fuentes.ms-prestamos").isEqualTo("OK");
        assertThat(RECIBIDAS).containsExactlyInAnyOrder(
                "usuarios /api/usuarios/3 auth=" + luis,
                "prestamos /api/prestamos/usuario/3 auth=" + luis);
    }

    @Test
    void siMsPrestamosSeCaeDevuelveElUsuarioConPrestamosNoDisponible() {
        RESPUESTAS.put("usuarios /api/usuarios/3", new Object[]{200, "{\"usuCodigo\":3,\"nombres\":\"Luis\"}"});
        RESPUESTAS.put("prestamos /api/prestamos/usuario/3", new Object[]{0, ""});

        cliente.get().uri("/api/gateway/usuarios/3/perfil-completo").header("X-API-KEY", "clave2026").header("Authorization", luis).exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.usuario.nombres").isEqualTo("Luis")
                .jsonPath("$.prestamos").isEqualTo("No disponible temporalmente")
                .jsonPath("$.fuentes.ms-prestamos").isEqualTo("NO DISPONIBLE");
    }

    @Test
    void siMsPrestamosRespondeErrorTambienSeDegrada() {
        RESPUESTAS.put("prestamos /api/prestamos/usuario/3", new Object[]{503, "{}"});

        cliente.get().uri("/api/gateway/usuarios/3/perfil-completo").header("X-API-KEY", "clave2026").header("Authorization", luis).exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.prestamos").isEqualTo("No disponible temporalmente");
    }

    @Test
    void siMsUsuariosSeCaeResponde503() {
        RESPUESTAS.put("usuarios /api/usuarios/3", new Object[]{0, ""});

        cliente.get().uri("/api/gateway/usuarios/3/perfil-completo").header("X-API-KEY", "clave2026").header("Authorization", luis).exchange()
                .expectStatus().isEqualTo(503)
                .expectBody().jsonPath("$.mensaje").isEqualTo("ms-usuarios no disponible");
    }

    @Test
    void siMsUsuariosRechazaSeDevuelveSuMismoError() {
        RESPUESTAS.put("usuarios /api/usuarios/9", new Object[]{404, "{\"mensaje\":\"Usuario no encontrado\"}"});

        cliente.get().uri("/api/gateway/usuarios/9/perfil-completo").header("X-API-KEY", "clave2026").header("Authorization", luis).exchange()
                .expectStatus().isNotFound()
                .expectBody().jsonPath("$.mensaje").isEqualTo("Usuario no encontrado");
    }

    @Test
    void elAgregadoTambienExigeApiKey() {
        cliente.get().uri("/api/gateway/usuarios/3/perfil-completo").exchange().expectStatus().isForbidden();
        assertThat(RECIBIDAS).isEmpty();
    }

    // ---------- JWT Authorizer (documento 12) ----------

    @Test
    void sinTokenResponde401YNoLlegaAlServicio() {
        cliente.get().uri("/api/prestamos/usuario/3").header("X-API-KEY", "clave2026").exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().valueEquals("WWW-Authenticate", "Bearer")
                .expectBody().jsonPath("$.origen").isEqualTo("api-gateway (JWT Authorizer)");
        assertThat(RECIBIDAS).isEmpty();
    }

    @Test
    void conTokenValidoPasaConXUserIdYXUserRole() {
        cliente.get().uri("/api/prestamos/usuario/3").header("X-API-KEY", "clave2026").header("Authorization", luis)
                .header("X-User-Role", "BIBLIOTECARIO")   // intento de suplantar la cabecera: el gateway la reemplaza
                .exchange().expectStatus().isOk();
        assertThat(RECIBIDAS).hasSize(1);
        assertThat(CABECERAS).containsExactly("X-User-Id=3 X-User-Role=DOCENTE");
    }

    @Test
    void unLectorNoPuedeHacerAccionesDeBibliotecario403() {   // paso 3: escalado de privilegios
        cliente.patch().uri("/api/usuarios/8/estado").header("X-API-KEY", "clave2026").header("Authorization", luis)
                .exchange()
                .expectStatus().isForbidden()
                .expectBody().jsonPath("$.mensaje").isEqualTo("Acceso denegado: se requiere rol BIBLIOTECARIO (su rol es DOCENTE)");
        cliente.get().uri("/api/prestamos/vencidos").header("X-API-KEY", "clave2026").header("Authorization", luis).exchange().expectStatus().isForbidden();
        assertThat(RECIBIDAS).isEmpty();
    }

    @Test
    void elBibliotecarioSiPuede() {
        cliente.get().uri("/api/prestamos/vencidos").header("X-API-KEY", "clave2026").header("Authorization", "Bearer " + TokensPrueba.token("1", "BIBLIOTECARIO"))
                .exchange().expectStatus().isOk();
    }

    @Test
    void unTokenManipuladoResponde401() {   // paso 4: cambiar el rol sin conocer la clave
        String falso = TokensPrueba.manipulado(TokensPrueba.token("3", "DOCENTE"), "BIBLIOTECARIO");
        cliente.get().uri("/api/prestamos/vencidos").header("X-API-KEY", "clave2026").header("Authorization", "Bearer " + falso).exchange()
                .expectStatus().isUnauthorized()
                .expectBody().jsonPath("$.mensaje").isEqualTo("Token inválido o manipulado: la firma no coincide");
        assertThat(RECIBIDAS).isEmpty();
    }

    @Test
    void unTokenVencidoResponde401() {
        String vencido = TokensPrueba.token("3", "DOCENTE", "ms-usuarios", java.time.Instant.now().minusSeconds(120), TokensPrueba.SECRETO);
        cliente.get().uri("/api/prestamos/usuario/3").header("X-API-KEY", "clave2026").header("Authorization", "Bearer " + vencido).exchange()
                .expectStatus().isUnauthorized().expectBody().jsonPath("$.mensaje").isEqualTo("El token ha expirado");
    }

    @Test
    void otroEmisorOOtraClaveResponde401() {
        String otroEmisor = TokensPrueba.token("3", "DOCENTE", "otro-sistema", java.time.Instant.now().plusSeconds(600), TokensPrueba.SECRETO);
        cliente.get().uri("/api/prestamos/usuario/3").header("X-API-KEY", "clave2026").header("Authorization", "Bearer " + otroEmisor).exchange()
                .expectStatus().isUnauthorized().expectBody().jsonPath("$.mensaje").isEqualTo("Emisor del token no confiable: otro-sistema");
        String otraClave = TokensPrueba.token("3", "DOCENTE", "ms-usuarios", java.time.Instant.now().plusSeconds(600), "otra-clave-secreta-de-al-menos-32-bytes-xx");
        cliente.get().uri("/api/prestamos/usuario/3").header("X-API-KEY", "clave2026").header("Authorization", "Bearer " + otraClave).exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void unTokenSinFirmaAlgNoneOMalFormadoResponde401() {
        cliente.get().uri("/api/prestamos/vencidos").header("X-API-KEY", "clave2026").header("Authorization", "Bearer " + TokensPrueba.sinFirma("1", "BIBLIOTECARIO"))
                .exchange().expectStatus().isUnauthorized();
        cliente.get().uri("/api/prestamos/vencidos").header("X-API-KEY", "clave2026").header("Authorization", "Bearer no-es-un-jwt")
                .exchange().expectStatus().isUnauthorized().expectBody().jsonPath("$.mensaje").isEqualTo("Token mal formado");
        assertThat(RECIBIDAS).isEmpty();
    }

    @Test
    void elLoginEsPublicoNoPideToken() {
        cliente.post().uri("/api/auth/login").header("X-API-KEY", "clave2026").exchange().expectStatus().isOk();
    }
}
