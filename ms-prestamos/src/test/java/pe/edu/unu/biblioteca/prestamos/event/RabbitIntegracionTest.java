package pe.edu.unu.biblioteca.prestamos.event;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.support.TransactionTemplate;
import pe.edu.unu.biblioteca.prestamos.entity.EstadoEvento;
import pe.edu.unu.biblioteca.prestamos.entity.EventoSalida;
import pe.edu.unu.biblioteca.prestamos.kafka.EspejoKafka;
import pe.edu.unu.biblioteca.prestamos.repository.EventoSalidaRepository;
import tools.jackson.databind.json.JsonMapper;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

// Envío real a RabbitMQ con confirmación (RNF09). Se omite si RabbitMQ no está en localhost:5672.
// No toca notificaciones.q: publica en un exchange de prueba y recibe en una cola temporal
// (anónima, exclusiva y auto-delete), así los mensajes reales quedan para ms-notificaciones.
@SpringBootTest
class RabbitIntegracionTest {

    static final String EXCHANGE_PRUEBA = "biblioteca.eventos.prueba";

    @Autowired EventoSalidaRepository repositorio;
    @Autowired RabbitTemplate rabbitTemplate;
    @Autowired AmqpAdmin amqpAdmin;
    @Autowired TransactionTemplate transaccion;
    @Autowired JsonMapper json;   // el mapper que autoconfigura Spring Boot (el mismo del outbox)
    @Autowired Clock clock;
    @Autowired EspejoKafka kafka;

    EventoSalida registro;

    @BeforeAll
    static void rabbitDisponible() {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress("localhost", 5672), 1000);
        } catch (Exception e) {
            assumeTrue(false, "RabbitMQ no responde en localhost:5672; se omite la prueba");
        }
    }

    @AfterEach
    void limpiar() {
        if (registro != null && registro.getCodigo() != null) {
            repositorio.deleteById(registro.getCodigo());   // deja la BD como estaba
        }
        amqpAdmin.deleteExchange(EXCHANGE_PRUEBA);
    }

    @Test
    void elEventoLlegaALaColaConSuJsonYMessageId() {
        // Topología temporal: exchange de prueba (auto-delete) + cola anónima con clave "#"
        TopicExchange exchange = new TopicExchange(EXCHANGE_PRUEBA, false, true);
        amqpAdmin.declareExchange(exchange);
        Queue cola = new AnonymousQueue();
        amqpAdmin.declareQueue(cola);
        amqpAdmin.declareBinding(BindingBuilder.bind(cola).to(exchange).with("#"));

        String eventoId = UUID.randomUUID().toString();
        EventoNotificacion evento = new EventoNotificacion(eventoId, TipoEvento.PRESTAMO_REGISTRADO,
                LocalDateTime.of(2026, 10, 10, 10, 0, 30), 2, "ana.rios@gmail.com", "Ana Ríos", 999, null,
                "Clean Code", LocalDate.of(2026, 10, 17), null, null, null);
        registro = new EventoSalida();
        registro.setEventoId(eventoId);
        registro.setTipo(evento.tipo().name());
        registro.setRoutingKey(evento.tipo().getRoutingKey());
        registro.setPayload(json.writeValueAsString(evento));
        registro.setEstado(EstadoEvento.PENDIENTE);
        registro.setIntentos(0);
        registro.setFechaCreacion(LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS));
        registro = repositorio.save(registro);

        // Mismo publicador de producción, apuntando al exchange de prueba
        PublicadorEventos publicador = new PublicadorEventos(repositorio, rabbitTemplate, transaccion, clock,
                EXCHANGE_PRUEBA, 5, kafka);
        publicador.enviarPendiente(eventoId);

        Message mensaje = rabbitTemplate.receive(cola.getName(), 5000);
        assertThat(mensaje).isNotNull();
        assertThat(mensaje.getMessageProperties().getMessageId()).isEqualTo(eventoId);
        assertThat(mensaje.getMessageProperties().getReceivedRoutingKey()).isEqualTo("prestamo.registrado");
        assertThat(mensaje.getMessageProperties().<String>getHeader("tipo")).isEqualTo("PRESTAMO_REGISTRADO");
        assertThat(new String(mensaje.getBody(), StandardCharsets.UTF_8))
                .contains("\"eventoId\":\"" + eventoId + "\"")
                .contains("\"nombreLector\":\"Ana Ríos\"")
                .contains("\"fecha\":\"2026-10-10T10:00:30\"")       // fechas ISO con el mapper de Boot
                .contains("\"fechaVencimiento\":\"2026-10-17\"");

        EventoSalida enviado = repositorio.findById(registro.getCodigo()).orElseThrow();
        assertThat(enviado.getEstado()).isEqualTo(EstadoEvento.ENVIADO);
        assertThat(enviado.getFechaEnvio()).isNotNull();
    }
}
