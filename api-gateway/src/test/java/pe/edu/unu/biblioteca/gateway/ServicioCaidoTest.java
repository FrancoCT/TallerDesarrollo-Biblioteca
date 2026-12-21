package pe.edu.unu.biblioteca.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.io.IOException;
import java.net.ServerSocket;

// Todos los microservicios apuntan a un puerto donde nadie escucha (como un contenedor apagado)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ServicioCaidoTest {

    @DynamicPropertySource
    static void serviciosApagados(DynamicPropertyRegistry registro) throws IOException {
        int libre;
        try (ServerSocket s = new ServerSocket(0)) { libre = s.getLocalPort(); }   // se cierra: queda sin nadie
        String apagado = "http://127.0.0.1:" + libre;
        for (String s : new String[]{"usuarios", "prestamos", "libros", "notificaciones"}) {
            registro.add("servicios." + s, () -> apagado);
        }
    }

    @Value("${local.server.port}")
    int puerto;

    @Test
    void unaRutaHaciaUnServicioApagadoResponde503ConElNombreDelServicio() {
        WebTestClient.bindToServer().baseUrl("http://localhost:" + puerto).build()
                .get().uri("/api/prestamos/usuario/3").header("X-API-KEY", "clave2026").header("Authorization", "Bearer " + TokensPrueba.token("3", "DOCENTE")).exchange()
                .expectStatus().isEqualTo(503)
                .expectBody().jsonPath("$.mensaje").isEqualTo("ms-prestamos no está disponible en este momento. Intente más tarde.");
    }

    @Test
    void elAgregadoSinMsUsuariosResponde503() {
        WebTestClient.bindToServer().baseUrl("http://localhost:" + puerto).build()
                .get().uri("/api/gateway/usuarios/3/perfil-completo").header("X-API-KEY", "clave2026").header("Authorization", "Bearer " + TokensPrueba.token("3", "DOCENTE")).exchange()
                .expectStatus().isEqualTo(503);
    }
}
