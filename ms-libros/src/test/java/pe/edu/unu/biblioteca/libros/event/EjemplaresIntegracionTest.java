package pe.edu.unu.biblioteca.libros.event;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import pe.edu.unu.biblioteca.libros.entity.Libro;
import pe.edu.unu.biblioteca.libros.repository.LibroRepository;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

// ejemplares.actualizados de ms-prestamos llega por RabbitMQ y recalcula los disponibles del catálogo.
// Usa la BD de Docker (localhost:3308) y RabbitMQ (localhost:5672); deja el libro 5 como estaba.
@SpringBootTest
class EjemplaresIntegracionTest {

    static final int LIBRO = 5;   // The Clean Coder: 3 de 3

    @MockitoBean PublicadorLibros publicador;   // que el arranque no publique el catálogo
    @Value("${eventos.exchange}") String exchange;
    @Autowired LibroRepository repositorio;
    @Autowired RabbitTemplate rabbitTemplate;

    short enUsoOriginal;
    LocalDateTime actualizadoOriginal;

    @BeforeEach
    void guardarEstado() {
        Libro l = repositorio.findById(LIBRO).orElseThrow();
        enUsoOriginal = l.getEnUso();
        actualizadoOriginal = l.getEnUsoActualizado();
    }

    @AfterEach
    void restaurar() {
        Libro l = repositorio.findById(LIBRO).orElseThrow();
        l.setEnUso(enUsoOriginal);
        l.setEnUsoActualizado(actualizadoOriginal);
        l.recalcularDisponibles();
        repositorio.save(l);
    }

    @Test
    void elEventoDeMsPrestamosLlegaPorRabbitYRecalculaLosDisponibles() throws Exception {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress("localhost", 5672), 1000);
        } catch (Exception e) {
            assumeTrue(false, "RabbitMQ no responde en localhost:5672; se omite la prueba");
        }
        String json = """
                {"eventoId":"7a2b1c00-0000-4000-8000-000000000005","tipo":"EJEMPLARES_ACTUALIZADOS",
                 "fecha":"%s","libCodigo":5,"enUso":%d}
                """.formatted(LocalDateTime.now(), enUsoOriginal + 2);
        rabbitTemplate.send(exchange, "ejemplares.actualizados", MessageBuilder.withBody(json.getBytes(StandardCharsets.UTF_8))
                .setContentType(MessageProperties.CONTENT_TYPE_JSON).build());

        short esperado = (short) Math.max(0, 3 - (enUsoOriginal + 2));
        Libro l = null;
        for (int i = 0; i < 50; i++) {   // el listener corre en otro hilo: hasta 10 s
            Thread.sleep(200);
            l = repositorio.findById(LIBRO).orElseThrow();
            if (l.getStockDisponible() == esperado) break;
        }
        assertThat(l.getEnUso()).isEqualTo((short) (enUsoOriginal + 2));
        assertThat(l.getStockDisponible()).isEqualTo(esperado);
    }
}
