package pe.edu.unu.biblioteca.prestamos.libro;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import pe.edu.unu.biblioteca.prestamos.entity.LibroCopia;
import pe.edu.unu.biblioteca.prestamos.repository.LibroCopiaRepository;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

// La copia local del libro se llena con el evento libro.* que llega por RabbitMQ (sin llamar a ms-libros).
// Usa la BD de Docker (localhost:3309) y RabbitMQ (localhost:5672); borra lo que crea.
@SpringBootTest
class LibroIntegracionTest {

    static final int LIBRO_NUEVO = 9101;

    @Value("${eventos.exchange}") String exchange;
    @Autowired LibroCopiaRepository repositorio;
    @Autowired RabbitTemplate rabbitTemplate;

    @AfterEach
    void limpiar() {
        repositorio.deleteById(LIBRO_NUEVO);
    }

    @Test
    void elEventoDeMsLibrosLlegaPorRabbitYCreaLaCopia() throws Exception {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress("localhost", 5672), 1000);
        } catch (Exception e) {
            assumeTrue(false, "RabbitMQ no responde en localhost:5672; se omite la prueba");
        }
        String json = """
                {"eventoId":"7a2b1c00-0000-4000-8000-000000009101","tipo":"LIBRO_REGISTRADO",
                 "fecha":"2026-12-20T10:00:00.5","libCodigo":9101,"isbn":"9780000091018",
                 "titulo":"Libro de prueba","autor":"Autora de prueba","ubicacion":"EST-99-Z",
                 "stockTotal":4,"activo":true}
                """;
        rabbitTemplate.send(exchange, "libro.registrado", MessageBuilder.withBody(json.getBytes(StandardCharsets.UTF_8))
                .setContentType(MessageProperties.CONTENT_TYPE_JSON).build());

        LibroCopia l = null;
        for (int i = 0; i < 50 && l == null; i++) {   // el listener corre en otro hilo: hasta 10 s
            Thread.sleep(200);
            l = repositorio.findById(LIBRO_NUEVO).orElse(null);
        }
        assertThat(l).isNotNull();
        assertThat(l.getStockTotal()).isEqualTo((short) 4);
        assertThat(l.getTitulo()).isEqualTo("Libro de prueba");
    }
}
