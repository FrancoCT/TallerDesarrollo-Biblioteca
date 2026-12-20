package pe.edu.unu.biblioteca.notificaciones.integracion;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import pe.edu.unu.biblioteca.notificaciones.config.RabbitConfig;
import pe.edu.unu.biblioteca.notificaciones.dto.EventoRecibido;
import pe.edu.unu.biblioteca.notificaciones.entity.EstadoNotificacion;
import pe.edu.unu.biblioteca.notificaciones.entity.Notificacion;
import pe.edu.unu.biblioteca.notificaciones.repository.NotificacionRepository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

// CU-10 de punta a punta: RabbitMQ real -> listener -> BD -> Mailpit (SMTP 1025, API 8025).
// Se omite si RabbitMQ o Mailpit no responden. Verifica también CP-16 (evento repetido = un solo correo).
@SpringBootTest
class FlujoCompletoIntegracionTest {

    static final String MAILPIT = "http://localhost:8025/api/v1/messages";

    @Autowired RabbitTemplate rabbitTemplate;
    @Autowired NotificacionRepository repositorio;
    @Autowired JsonMapper json;

    final HttpClient http = HttpClient.newHttpClient();
    String eventoId;

    @BeforeAll
    static void infraestructuraDisponible() {
        assumeTrue(responde(5672), "RabbitMQ no responde en localhost:5672; se omite la prueba");
        assumeTrue(responde(1025), "Mailpit no responde en localhost:1025; se omite la prueba");
    }

    static boolean responde(int puerto) {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress("localhost", puerto), 1000);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    @AfterEach
    void limpiar() {
        if (eventoId != null) {
            repositorio.findByEventoId(eventoId).ifPresent(repositorio::delete);   // deja la BD como estaba
        }
    }

    @Test
    void elEventoGeneraUnSoloCorreoAunqueLlegueDosVeces() throws Exception {
        eventoId = UUID.randomUUID().toString();
        int preCodigo = 900_000 + (int) (System.nanoTime() % 99_999);   // asunto único en la bandeja
        String asunto = "Comprobante de préstamo N.º " + preCodigo;
        EventoRecibido evento = new EventoRecibido(eventoId, "PRESTAMO_REGISTRADO",
                LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS), 2, "ana.rios@gmail.com", "Ana Ríos",
                preCodigo, null, "Clean Code", LocalDate.now().plusDays(14), null, null, null, null, null);

        publicar(evento);
        Notificacion n = esperarEstado(EstadoNotificacion.ENVIADO);
        assertThat(n.getAsunto()).isEqualTo(asunto);
        assertThat(n.getIntentos()).isEqualTo(1);
        assertThat(correosConAsunto(asunto)).isEqualTo(1);

        // CP-16: el mismo evento otra vez -> se descarta
        publicar(evento);
        Thread.sleep(3000);
        Notificacion despues = repositorio.findByEventoId(eventoId).orElseThrow();
        assertThat(despues.getCodigo()).isEqualTo(n.getCodigo());
        assertThat(despues.getIntentos()).isEqualTo(1);
        assertThat(correosConAsunto(asunto)).isEqualTo(1);
    }

    // Mismo formato que PublicadorEventos de ms-prestamos
    void publicar(EventoRecibido evento) {
        Message mensaje = MessageBuilder.withBody(json.writeValueAsBytes(evento))
                .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                .setMessageId(evento.eventoId())
                .setHeader("tipo", evento.tipo())
                .build();
        rabbitTemplate.send(RabbitConfig.EXCHANGE, "prestamo.registrado", mensaje);
    }

    // Sondeo cada 500 ms, hasta 15 s
    Notificacion esperarEstado(EstadoNotificacion estado) throws InterruptedException {
        long limite = System.currentTimeMillis() + 15_000;
        while (System.currentTimeMillis() < limite) {
            Optional<Notificacion> n = repositorio.findByEventoId(eventoId);
            if (n.isPresent() && n.get().getEstado() == estado) {
                return n.get();
            }
            Thread.sleep(500);
        }
        throw new AssertionError("La notificación " + eventoId + " no llegó a " + estado + " en 15 s");
    }

    long correosConAsunto(String asunto) throws Exception {
        HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create(MAILPIT)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        JsonNode mensajes = json.readTree(r.body()).path("messages");
        long total = 0;
        for (JsonNode m : mensajes) {
            if (asunto.equals(m.path("Subject").asString())) {
                total++;
            }
        }
        return total;
    }
}
