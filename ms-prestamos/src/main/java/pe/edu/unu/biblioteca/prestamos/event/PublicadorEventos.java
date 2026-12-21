package pe.edu.unu.biblioteca.prestamos.event;

import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import pe.edu.unu.biblioteca.prestamos.entity.EstadoEvento;
import pe.edu.unu.biblioteca.prestamos.entity.EventoSalida;
import pe.edu.unu.biblioteca.prestamos.kafka.EspejoKafka;
import pe.edu.unu.biblioteca.prestamos.repository.EventoSalidaRepository;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.TimeUnit;

// Envía los eventos del outbox a RabbitMQ con confirmación del broker (RNF09, CP-15).
// Nunca lanza excepciones: si RabbitMQ no confirma, el evento queda PENDIENTE para el reintento.
@Slf4j
@Component
public class PublicadorEventos {

    private static final int MAX_ERROR = 300;

    private final EventoSalidaRepository repositorio;
    private final RabbitTemplate rabbitTemplate;
    private final TransactionTemplate transaccion;
    private final Clock clock;
    private final String exchange;
    private final long segundosConfirmacion;
    private final EspejoKafka kafka;

    public PublicadorEventos(EventoSalidaRepository repositorio, RabbitTemplate rabbitTemplate,
                             TransactionTemplate transaccion, Clock clock,
                             @Value("${eventos.exchange}") String exchange,
                             @Value("${eventos.confirmacion-segundos}") long segundosConfirmacion,
                             EspejoKafka kafka) {
        this.repositorio = repositorio;
        this.rabbitTemplate = rabbitTemplate;
        this.transaccion = transaccion;
        this.clock = clock;
        this.exchange = exchange;
        this.segundosConfirmacion = segundosConfirmacion;
        this.kafka = kafka;
    }

    public void enviarPendiente(String eventoId) {
        EventoSalida evento = repositorio.findByEventoId(eventoId).orElse(null);
        if (evento == null || evento.getEstado() == EstadoEvento.ENVIADO) {
            return;
        }
        try {
            Message mensaje = MessageBuilder.withBody(evento.getPayload().getBytes(StandardCharsets.UTF_8))
                    .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                    .setContentEncoding(StandardCharsets.UTF_8.name())
                    .setMessageId(eventoId)
                    .setDeliveryMode(MessageDeliveryMode.PERSISTENT)
                    .setHeader("tipo", evento.getTipo())
                    .build();
            CorrelationData correlacion = new CorrelationData(eventoId);
            rabbitTemplate.send(exchange, evento.getRoutingKey(), mensaje, correlacion);
            CorrelationData.Confirm confirmacion = correlacion.getFuture().get(segundosConfirmacion, TimeUnit.SECONDS);

            if (!confirmacion.ack()) {
                registrarFallo(evento.getCodigo(), "RabbitMQ rechazó el mensaje (nack): " + confirmacion.reason());
            } else if (correlacion.getReturned() != null) {
                registrarFallo(evento.getCodigo(), "Mensaje sin cola de destino: " + correlacion.getReturned().getReplyText());
            } else {
                registrarEnvio(evento.getCodigo());
                kafka.publicar(evento.getPayload());   // actividades 5 y 6: copia en Kafka, solo si RabbitMQ lo confirmó
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            registrarFallo(evento.getCodigo(), "Envío interrumpido");
        } catch (Exception e) {   // RabbitMQ caído, timeout de confirmación u otro error
            registrarFallo(evento.getCodigo(), e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    // Tarea cada 30 s: reintenta los pendientes más antiguos
    public void reenviarPendientes() {
        for (EventoSalida e : repositorio.findTop50ByEstadoOrderByFechaCreacionAsc(EstadoEvento.PENDIENTE)) {
            enviarPendiente(e.getEventoId());
        }
    }

    // Cada actualización en su propia transacción: se ejecuta después del commit del negocio
    private void registrarEnvio(Integer codigo) {
        transaccion.executeWithoutResult(s -> repositorio.findById(codigo).ifPresent(e -> {
            e.setEstado(EstadoEvento.ENVIADO);
            e.setFechaEnvio(LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS));
            e.setUltimoError(null);
            repositorio.save(e);
        }));
    }

    private void registrarFallo(Integer codigo, String error) {
        log.warn("No se pudo enviar el evento {} a RabbitMQ; queda PENDIENTE: {}", codigo, error);
        try {
            transaccion.executeWithoutResult(s -> repositorio.findById(codigo).ifPresent(e -> {
                e.setIntentos(e.getIntentos() + 1);
                e.setUltimoError(error.length() > MAX_ERROR ? error.substring(0, MAX_ERROR) : error);
                repositorio.save(e);
            }));
        } catch (RuntimeException ex) {
            log.warn("No se pudo actualizar el evento {} del outbox: {}", codigo, ex.getMessage());
        }
    }
}
