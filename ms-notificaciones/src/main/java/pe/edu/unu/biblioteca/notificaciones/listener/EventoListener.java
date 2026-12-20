package pe.edu.unu.biblioteca.notificaciones.listener;

import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import pe.edu.unu.biblioteca.notificaciones.dto.EventoRecibido;
import pe.edu.unu.biblioteca.notificaciones.service.NotificacionService;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

// Consume los eventos de ms-prestamos (RF11). Cada llamada a este método es un intento.
@Slf4j
@Component
public class EventoListener {

    private final JsonMapper json;   // el mapper que autoconfigura Spring Boot (Jackson 3)
    private final NotificacionService servicio;

    public EventoListener(JsonMapper json, NotificacionService servicio) {
        this.json = json;
        this.servicio = servicio;
    }

    @RabbitListener(queues = "${notificaciones.cola}")
    public void recibir(Message mensaje) {
        log.info("Mensaje recibido (messageId={}, clave={})", mensaje.getMessageProperties().getMessageId(),
                mensaje.getMessageProperties().getReceivedRoutingKey());
        EventoRecibido evento;
        try {
            evento = json.readValue(mensaje.getBody(), EventoRecibido.class);
        } catch (JacksonException ex) {
            log.warn("Mensaje con JSON inválido enviado a la DLQ: {}", ex.getOriginalMessage());
            throw new AmqpRejectAndDontRequeueException("JSON inválido", ex);
        }
        servicio.procesar(evento);
    }
}
