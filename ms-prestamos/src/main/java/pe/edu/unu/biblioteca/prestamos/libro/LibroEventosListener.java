package pe.edu.unu.biblioteca.prestamos.libro;

import lombok.RequiredArgsConstructor;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

// Consume los eventos libro.* de ms-libros (cola propia: prestamos.libros.q).
// Un mensaje inválido va directo a la DLQ; un error de BD se reintenta (ver RabbitConfig).
@Component
@RequiredArgsConstructor
public class LibroEventosListener {

    private final JsonMapper json;
    private final LibroCopiaService libros;

    @RabbitListener(queues = "${eventos.cola-libros}")
    public void recibir(Message mensaje) {
        LibroEventoRecibido evento;
        try {
            evento = json.readValue(mensaje.getBody(), LibroEventoRecibido.class);
        } catch (JacksonException e) {
            throw new AmqpRejectAndDontRequeueException("JSON inválido: " + e.getOriginalMessage(), e);
        }
        if (!evento.esValido()) {
            throw new AmqpRejectAndDontRequeueException("Evento de libro incompleto: " + evento);
        }
        libros.aplicar(evento);
    }
}
