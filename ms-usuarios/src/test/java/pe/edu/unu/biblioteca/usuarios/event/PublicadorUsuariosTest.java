package pe.edu.unu.biblioteca.usuarios.event;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import pe.edu.unu.biblioteca.usuarios.kafka.EspejoKafka;
import tools.jackson.databind.json.JsonMapper;

import java.net.ConnectException;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PublicadorUsuariosTest {

    @Mock RabbitTemplate rabbitTemplate;
    @Mock EspejoKafka kafka;

    final LocalDateTime ahora = LocalDateTime.of(2026, 12, 20, 10, 0);

    private PublicadorUsuarios publicador() {
        return new PublicadorUsuarios(rabbitTemplate, JsonMapper.builder().build(), "biblioteca.eventos", kafka);
    }

    private UsuarioEvento eventoDeLuis() {
        return new UsuarioEvento("e1", "USUARIO_ACTUALIZADO", ahora, 3, "2020000003", "70000003", "Luis", "Paz",
                "luis.paz@gmail.com", "DOCENTE", true);
    }

    @Test
    void publicaEnRabbitYCopiaEnKafkaConLaClaveDelUsuario() {
        publicador().publicar(eventoDeLuis());

        verify(rabbitTemplate).send(eq("biblioteca.eventos"), eq("usuario.actualizado"), any(Message.class));
        ArgumentCaptor<String> json = ArgumentCaptor.forClass(String.class);
        verify(kafka).publicar(eq("usuario-3"), json.capture());   // misma clave -> misma partición
        assertThat(json.getValue()).contains("\"tipo\":\"USUARIO_ACTUALIZADO\"", "\"usuCodigo\":3");
        verify(kafka).publicarEstado("usuario-3", json.getValue());   // actividad 6: mismo valor en el topic compactado
    }

    @Test
    void siRabbitEstaCaidoIgualSeCopiaEnKafka() {
        doThrow(new AmqpConnectException(new ConnectException("Connection refused")))
                .when(rabbitTemplate).send(anyString(), anyString(), any(Message.class));

        publicador().publicar(eventoDeLuis());

        verify(kafka).publicar(eq("usuario-3"), anyString());
        verify(kafka).publicarEstado(eq("usuario-3"), anyString());
    }

    @Test
    void losCodigosDeVerificacionNoSeCopianEnKafka() {   // llevan el código de 6 dígitos en claro
        publicador().publicar(new CodigoCuentaEvento("e2", "CODIGO_VERIFICACION", ahora, 3, "luis@unu.edu.pe",
                "Luis Paz", "123456", 15));

        verify(rabbitTemplate).send(anyString(), anyString(), any(Message.class));
        verifyNoInteractions(kafka);
    }
}
