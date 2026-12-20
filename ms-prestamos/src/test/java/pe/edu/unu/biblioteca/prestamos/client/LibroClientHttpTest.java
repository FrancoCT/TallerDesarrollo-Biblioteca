package pe.edu.unu.biblioteca.prestamos.client;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import pe.edu.unu.biblioteca.prestamos.client.dto.StockRequest;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

// Sin perfil: LibroClient es el cliente Feign real y hace HTTP de verdad contra un servidor de prueba del JDK.
// Detecta que el cliente HTTP de Feign soporte PATCH (el cliente por defecto del JDK lo rechaza).
@SpringBootTest
class LibroClientHttpTest {

    private static HttpServer servidor;
    private static volatile String metodo;
    private static volatile String ruta;
    private static volatile String cuerpo;
    private static volatile String autorizacion;

    @DynamicPropertySource
    static void apuntarAlServidorDePrueba(DynamicPropertyRegistry registry) throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("localhost", 0), 0);   // puerto libre
        servidor.createContext("/api/libros", intercambio -> {
            metodo = intercambio.getRequestMethod();
            ruta = intercambio.getRequestURI().getPath();
            cuerpo = new String(intercambio.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            autorizacion = intercambio.getRequestHeaders().getFirst("Authorization");
            intercambio.sendResponseHeaders(204, -1);
            intercambio.close();
        });
        servidor.start();
        registry.add("clientes.libros.url", () -> "http://localhost:" + servidor.getAddress().getPort());
    }

    @AfterAll
    static void detenerServidor() {
        if (servidor != null) {
            servidor.stop(0);
        }
    }

    @Autowired LibroClient libroClient;

    @Test
    void actualizarStockLlegaComoPatchConCuerpoYToken() {
        libroClient.actualizarStock(5, StockRequest.descontar());

        assertThat(metodo).isEqualTo("PATCH");
        assertThat(ruta).isEqualTo("/api/libros/5/stock");
        assertThat(cuerpo.replace(" ", "")).isEqualTo("{\"operacion\":\"DESCONTAR\"}");
        assertThat(autorizacion).startsWith("Bearer ").hasSizeGreaterThan("Bearer ".length());
    }
}
