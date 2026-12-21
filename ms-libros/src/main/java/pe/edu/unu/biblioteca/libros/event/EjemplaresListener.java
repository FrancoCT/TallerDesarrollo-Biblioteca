package pe.edu.unu.biblioteca.libros.event;

import lombok.RequiredArgsConstructor;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import pe.edu.unu.biblioteca.libros.service.LibroService;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

// Consume ejemplares.* de ms-prestamos (cola propia libros.ejemplares.q).
// Un mensaje inválido va directo a la DLQ; un error de BD se reintenta (ver EventosConfig).
@Component
@RequiredArgsConstructor
public class EjemplaresListener {

    private final JsonMapper json;
    private final LibroService libroService;

    @RabbitListener(queues = "${eventos.cola-ejemplares}")
    public void recibir(Message mensaje) {
        EjemplaresRecibido evento;
        try {
            evento = json.readValue(mensaje.getBody(), EjemplaresRecibido.class);
        } catch (JacksonException e) {
            throw new AmqpRejectAndDontRequeueException("JSON inválido: " + e.getOriginalMessage(), e);
        }
        if (!evento.esValido()) {
            throw new AmqpRejectAndDontRequeueException("Evento de ejemplares incompleto: " + evento);
        }
        libroService.aplicarEjemplaresEnUso(evento.libCodigo(), evento.enUso(), evento.fecha());
    }
}
