package pe.edu.unu.biblioteca.prestamos.libro;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class LibroEventosListenerTest {

    @Mock LibroCopiaService libros;

    private LibroEventosListener listener() {
        return new LibroEventosListener(JsonMapper.builder().build(), libros);
    }

    private static Message mensaje(String json) {
        return new Message(json.getBytes(StandardCharsets.UTF_8), new MessageProperties());
    }

    @Test
    void eventoValidoSeAplicaALaCopia() {
        listener().recibir(mensaje("""
                {"eventoId":"e1","tipo":"LIBRO_ACTUALIZADO","fecha":"2026-12-20T10:00:00.123456","libCodigo":4,
                 "isbn":"9780134685991","titulo":"Effective Java","autor":"Joshua Bloch","ubicacion":"EST-02-B",
                 "stockTotal":5,"activo":true,"editorial":"se ignora"}
                """));

        ArgumentCaptor<LibroEventoRecibido> c = ArgumentCaptor.forClass(LibroEventoRecibido.class);
        verify(libros).aplicar(c.capture());
        assertThat(c.getValue().stockTotal()).isEqualTo(5);
    }

    @Test
    void jsonInvalidoVaALaDlqSinReintentos() {
        assertThatThrownBy(() -> listener().recibir(mensaje("{no es json")))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
        verifyNoInteractions(libros);
    }

    @Test
    void eventoIncompletoVaALaDlq() {
        assertThatThrownBy(() -> listener().recibir(mensaje("{\"eventoId\":\"e1\",\"libCodigo\":4,\"isbn\":\"123\"}")))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
        verifyNoInteractions(libros);
    }
}
