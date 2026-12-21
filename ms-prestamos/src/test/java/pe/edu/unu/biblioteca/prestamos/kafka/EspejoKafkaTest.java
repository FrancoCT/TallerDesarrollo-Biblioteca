package pe.edu.unu.biblioteca.prestamos.kafka;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import tools.jackson.databind.json.JsonMapper;

import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EspejoKafkaTest {

    @Mock KafkaTemplate<String, String> kafka;

    private EspejoKafka espejo() {
        return new EspejoKafka(kafka, JsonMapper.builder().build(), "prestamos.eventos");
    }

    @Test
    void laClaveAgrupaPorLectorOPorLibro() {   // misma clave -> misma partición -> orden garantizado
        assertThat(espejo().clave("{\"eventoId\":\"e1\",\"usuCodigo\":3,\"libCodigo\":5}")).isEqualTo("usuario-3");
        assertThat(espejo().clave("{\"eventoId\":\"e2\",\"libCodigo\":5,\"enUso\":1}")).isEqualTo("libro-5");
        assertThat(espejo().clave("{\"eventoId\":\"e3\"}")).isEqualTo("e3");
        assertThat(espejo().clave("no es json")).isNull();
    }

    @Test
    void publicaEnElTopicConLaClave() {
        when(kafka.send(anyString(), any(), anyString()))
                .thenReturn(CompletableFuture.<SendResult<String, String>>failedFuture(new IllegalStateException("sin broker")));
        String payload = "{\"eventoId\":\"e1\",\"usuCodigo\":3}";

        espejo().publicar(payload);   // un fallo asíncrono solo se registra en el log

        verify(kafka).send("prestamos.eventos", "usuario-3", payload);
    }

    @Test
    void siKafkaEstaApagadoNoFalla() {
        when(kafka.send(anyString(), any(), anyString())).thenThrow(new RuntimeException("max.block.ms agotado"));

        assertThatCode(() -> espejo().publicar("{\"libCodigo\":5}")).doesNotThrowAnyException();
    }
}
