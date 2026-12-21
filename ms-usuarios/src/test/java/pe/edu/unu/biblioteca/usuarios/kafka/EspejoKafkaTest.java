package pe.edu.unu.biblioteca.usuarios.kafka;

import org.apache.kafka.common.errors.TimeoutException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EspejoKafkaTest {

    @Mock KafkaTemplate<String, String> kafka;

    private EspejoKafka espejo() {
        return new EspejoKafka(kafka, "usuarios.eventos", "usuarios.estado");
    }

    @Test
    void elHistorialVaAlTopicConRetencionYElEstadoAlCompactado() {
        when(kafka.send(anyString(), anyString(), anyString())).thenReturn(new CompletableFuture<SendResult<String, String>>());

        espejo().publicar("usuario-8", "{\"activo\":true}");
        espejo().publicarEstado("usuario-8", "{\"activo\":false}");

        verify(kafka).send("usuarios.eventos", "usuario-8", "{\"activo\":true}");
        verify(kafka).send("usuarios.estado", "usuario-8", "{\"activo\":false}");
    }

    @Test
    void siKafkaEstaCaidoNoFalla() {
        when(kafka.send(anyString(), anyString(), anyString())).thenThrow(new TimeoutException("max.block.ms"));

        assertThatCode(() -> espejo().publicarEstado("usuario-8", "{}")).doesNotThrowAnyException();
    }

    @Test
    void siKafkaRechazaElEnvioSoloSeRegistra() {
        when(kafka.send(anyString(), anyString(), anyString()))
                .thenReturn(CompletableFuture.failedFuture(new TimeoutException("sin broker")));

        assertThatCode(() -> espejo().publicar("usuario-8", "{}")).doesNotThrowAnyException();
    }
}
