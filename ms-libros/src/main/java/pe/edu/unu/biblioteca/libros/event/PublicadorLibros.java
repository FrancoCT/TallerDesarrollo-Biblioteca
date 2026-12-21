package pe.edu.unu.biblioteca.libros.event;

import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;

// Envía el evento DESPUÉS del commit y en otro hilo: la respuesta HTTP no espera a RabbitMQ.
// Si RabbitMQ está caído solo se registra un aviso: la gestión del libro NO falla.
// Un evento perdido se corrige solo: al arrancar, ms-libros vuelve a publicar todos los libros (SincronizadorLibros).
@Slf4j
@Component
public class PublicadorLibros {

    private final RabbitTemplate rabbitTemplate;
    private final JsonMapper json;
    private final String exchange;

    public PublicadorLibros(RabbitTemplate rabbitTemplate, JsonMapper json, @Value("${eventos.exchange}") String exchange) {
        this.rabbitTemplate = rabbitTemplate;
        this.json = json;
        this.exchange = exchange;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void alConfirmar(LibroEvento evento) {
        publicar(evento);
    }

    public boolean publicar(LibroEvento evento) {
        try {
            Message mensaje = MessageBuilder.withBody(json.writeValueAsBytes(evento))
                    .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                    .setContentEncoding(StandardCharsets.UTF_8.name())
                    .setMessageId(evento.eventoId())
                    .setDeliveryMode(MessageDeliveryMode.PERSISTENT)
                    .setHeader("tipo", evento.tipo())
                    .build();
            rabbitTemplate.send(exchange, evento.routingKey(), mensaje);
            log.info("Evento {} publicado para el libro {}", evento.tipo(), evento.libCodigo());
            return true;
        } catch (AmqpException e) {
            log.warn("No se pudo publicar {} del libro {} (RabbitMQ no disponible): {}",
                    evento.tipo(), evento.libCodigo(), e.getMessage());
            return false;
        }
    }
}
