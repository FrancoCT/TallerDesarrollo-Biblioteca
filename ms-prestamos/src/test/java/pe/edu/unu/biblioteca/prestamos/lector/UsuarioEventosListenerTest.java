package pe.edu.unu.biblioteca.prestamos.lector;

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
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class UsuarioEventosListenerTest {

    @Mock LectorService lectores;

    private UsuarioEventosListener listener() {
        return new UsuarioEventosListener(JsonMapper.builder().build(), lectores);
    }

    private static Message mensaje(String json) {
        return new Message(json.getBytes(StandardCharsets.UTF_8), new MessageProperties());
    }

    @Test
    void eventoValidoSeAplicaALaCopia() {
        listener().recibir(mensaje("""
                {"eventoId":"e1","tipo":"USUARIO_DESACTIVADO","fecha":"2026-12-20T10:00:00","usuCodigo":2,
                 "codigoUniversitario":"2021000002","dni":"70000002","nombres":"Ana","apellidos":"Ríos",
                 "correo":"ana.rios@gmail.com","tipoUsuario":"ALUMNO","activo":false,"campoNuevo":"se ignora"}
                """));

        ArgumentCaptor<UsuarioEventoRecibido> c = ArgumentCaptor.forClass(UsuarioEventoRecibido.class);
        verify(lectores).aplicar(c.capture());
        assertThat(c.getValue().activo()).isFalse();
        assertThat(c.getValue().fecha()).isEqualTo(LocalDateTime.of(2026, 12, 20, 10, 0, 0));
    }

    @Test
    void jsonInvalidoVaALaDlqSinReintentos() {
        assertThatThrownBy(() -> listener().recibir(mensaje("{no es json")))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
        verifyNoInteractions(lectores);
    }

    @Test
    void eventoIncompletoVaALaDlq() {
        assertThatThrownBy(() -> listener().recibir(mensaje("{\"eventoId\":\"e1\",\"usuCodigo\":2}")))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
        verifyNoInteractions(lectores);
    }
}
