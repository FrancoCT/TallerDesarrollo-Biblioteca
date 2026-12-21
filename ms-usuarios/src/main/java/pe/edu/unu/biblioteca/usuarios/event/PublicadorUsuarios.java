package pe.edu.unu.biblioteca.usuarios.event;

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
import pe.edu.unu.biblioteca.usuarios.kafka.EspejoKafka;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;

// Envía el evento a RabbitMQ DESPUÉS del commit y en otro hilo: la respuesta HTTP no espera a RabbitMQ.
// Si RabbitMQ está caído solo se registra un aviso; el registro o la edición del usuario NO fallan.
// Un evento perdido no deja a ms-prestamos sin el lector: allí la copia también se completa con el JWT.
@Slf4j
@Component
public class PublicadorUsuarios {

    private final RabbitTemplate rabbitTemplate;
    private final JsonMapper json;
    private final String exchange;
    private final EspejoKafka kafka;

    public PublicadorUsuarios(RabbitTemplate rabbitTemplate, JsonMapper json,
                              @Value("${eventos.exchange}") String exchange, EspejoKafka kafka) {
        this.rabbitTemplate = rabbitTemplate;
        this.json = json;
        this.exchange = exchange;
        this.kafka = kafka;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void publicar(EventoSaliente evento) {
        try {
            Message mensaje = MessageBuilder.withBody(json.writeValueAsBytes(evento))
                    .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                    .setContentEncoding(StandardCharsets.UTF_8.name())
                    .setMessageId(evento.eventoId())
                    .setDeliveryMode(MessageDeliveryMode.PERSISTENT)
                    .setHeader("tipo", evento.tipo())
                    .build();
            rabbitTemplate.send(exchange, evento.routingKey(), mensaje);
            log.info("Evento {} publicado para el usuario {}", evento.tipo(), evento.usuCodigo());
        } catch (AmqpException e) {
            log.warn("No se pudo publicar {} del usuario {} (RabbitMQ no disponible): {}",
                    evento.tipo(), evento.usuCodigo(), e.getMessage());
        }
        // Copia en Kafka: historial de 1 minuto (actividad 5) y último estado de la cuenta (actividad 6).
        // Los eventos cuenta.* NO se copian: llevan el código de verificación
        if (evento instanceof UsuarioEvento) {
            String clave = "usuario-" + evento.usuCodigo();
            String valor = json.writeValueAsString(evento);
            kafka.publicar(clave, valor);
            kafka.publicarEstado(clave, valor);
        }
    }
}
