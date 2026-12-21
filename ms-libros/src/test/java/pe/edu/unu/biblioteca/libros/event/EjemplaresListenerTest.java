package pe.edu.unu.biblioteca.libros.event;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import pe.edu.unu.biblioteca.libros.service.LibroService;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class EjemplaresListenerTest {

    @Mock LibroService libroService;

    private EjemplaresListener listener() {
        return new EjemplaresListener(JsonMapper.builder().build(), libroService);
    }

    private static Message mensaje(String json) {
        return new Message(json.getBytes(StandardCharsets.UTF_8), new MessageProperties());
    }

    @Test
    void eventoValidoActualizaLosEjemplaresEnUso() {
        listener().recibir(mensaje("""
                {"eventoId":"e1","tipo":"EJEMPLARES_ACTUALIZADOS","fecha":"2026-12-20T10:00:00.123456",
                 "libCodigo":2,"enUso":3,"otroCampo":"se ignora"}
                """));

        verify(libroService).aplicarEjemplaresEnUso(2, 3, LocalDateTime.of(2026, 12, 20, 10, 0, 0, 123_456_000));
    }

    @Test
    void jsonInvalidoVaALaDlqSinReintentos() {
        assertThatThrownBy(() -> listener().recibir(mensaje("{no es json")))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
        verifyNoInteractions(libroService);
    }

    @Test
    void eventoIncompletoOFueraDeRangoVaALaDlq() {
        for (String json : new String[] {
                "{\"libCodigo\":2,\"enUso\":1}",                                       // sin fecha
                "{\"fecha\":\"2026-12-20T10:00:00\",\"libCodigo\":2,\"enUso\":-1}",    // negativo
                "{\"fecha\":\"2026-12-20T10:00:00\",\"libCodigo\":0,\"enUso\":1}",     // libro inválido
                "{\"fecha\":\"2026-12-20T10:00:00\",\"libCodigo\":2}"}) {               // sin enUso
            assertThatThrownBy(() -> listener().recibir(mensaje(json)))
                    .as(json).isInstanceOf(AmqpRejectAndDontRequeueException.class);
        }
        verifyNoInteractions(libroService);
    }
}
