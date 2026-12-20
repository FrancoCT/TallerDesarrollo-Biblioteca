package pe.edu.unu.biblioteca.prestamos.lector;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

// Consume los eventos usuario.* de ms-usuarios (cola propia: prestamos.usuarios.q).
// Un mensaje inválido va directo a la DLQ; un error de BD se reintenta (ver RabbitConfig).
@Slf4j
@Component
@RequiredArgsConstructor
public class UsuarioEventosListener {

    private final JsonMapper json;
    private final LectorService lectores;

    @RabbitListener(queues = "${eventos.cola-usuarios}")
    public void recibir(Message mensaje) {
        UsuarioEventoRecibido evento;
        try {
            evento = json.readValue(mensaje.getBody(), UsuarioEventoRecibido.class);
        } catch (JacksonException e) {
            throw new AmqpRejectAndDontRequeueException("JSON inválido: " + e.getOriginalMessage(), e);
        }
        if (!evento.esValido()) {
            throw new AmqpRejectAndDontRequeueException("Evento de usuario incompleto: " + evento);
        }
        lectores.aplicar(evento);
    }
}
