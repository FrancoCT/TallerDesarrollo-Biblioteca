package pe.edu.unu.biblioteca.libros.event;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import pe.edu.unu.biblioteca.libros.entity.Libro;
import tools.jackson.databind.json.JsonMapper;

import java.net.ConnectException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PublicadorLibrosTest {

    @Mock RabbitTemplate rabbitTemplate;

    final LocalDateTime ahora = LocalDateTime.of(2026, 12, 20, 10, 0);

    private PublicadorLibros publicador() {
        return new PublicadorLibros(rabbitTemplate, JsonMapper.builder().build(), "biblioteca.eventos");
    }

    private static Libro libro(int id, boolean activo) {
        Libro l = new Libro();
        l.setCodigo(id);
        l.setIsbn("9780134685991");
        l.setTitulo("Effective Java");
        l.setAutor("Joshua Bloch");
        l.setUbicacion("EST-02-B");
        l.setStockTotal((short) 3);
        l.setEstado(activo);
        return l;
    }

    @Test
    void laClaveDeRuteoSaleDelTipo() {
        assertThat(LibroEvento.de(libro(4, true), LibroEvento.REGISTRADO, ahora).routingKey()).isEqualTo("libro.registrado");
        assertThat(LibroEvento.de(libro(4, true), LibroEvento.ACTUALIZADO, ahora).routingKey()).isEqualTo("libro.actualizado");
        assertThat(LibroEvento.de(libro(4, true), LibroEvento.SINCRONIZADO, ahora).routingKey()).isEqualTo("libro.sincronizado");
    }

    @Test
    void publicaElEstadoCompletoDelLibroComoJsonPersistente() {
        LibroEvento evento = LibroEvento.de(libro(4, false), LibroEvento.ACTUALIZADO, ahora);

        assertThat(publicador().publicar(evento)).isTrue();

        ArgumentCaptor<Message> m = ArgumentCaptor.forClass(Message.class);
        verify(rabbitTemplate).send(eq("biblioteca.eventos"), eq("libro.actualizado"), m.capture());
        String json = new String(m.getValue().getBody(), StandardCharsets.UTF_8);
        assertThat(json).contains("\"libCodigo\":4", "\"isbn\":\"9780134685991\"", "\"stockTotal\":3",
                "\"activo\":false", "\"fecha\":\"2026-12-20T10:00:00\"");
        assertThat(m.getValue().getMessageProperties().getMessageId()).isEqualTo(evento.eventoId());
        assertThat(m.getValue().getMessageProperties().getDeliveryMode()).isEqualTo(MessageDeliveryMode.PERSISTENT);
    }

    @Test
    void siRabbitEstaCaidoNoFallaSoloDevuelveFalse() {   // la gestión del libro no depende de RabbitMQ
        doThrow(new AmqpConnectException(new ConnectException("Connection refused")))
                .when(rabbitTemplate).send(anyString(), anyString(), any(Message.class));

        assertThat(publicador().publicar(LibroEvento.de(libro(4, true), LibroEvento.REGISTRADO, ahora))).isFalse();
    }

    @Test
    void alConfirmarPublica() {
        publicador().alConfirmar(LibroEvento.de(libro(4, true), LibroEvento.REGISTRADO, ahora));
        verify(rabbitTemplate).send(eq("biblioteca.eventos"), eq("libro.registrado"), any(Message.class));
    }

    @Test
    void alArrancarPublicaTodoElCatalogoComoSincronizado() {
        var repo = mock(pe.edu.unu.biblioteca.libros.repository.LibroRepository.class);
        when(repo.findAll()).thenReturn(List.of(libro(1, true), libro(7, false)));
        var publicador = mock(PublicadorLibros.class);
        when(publicador.publicar(any())).thenReturn(true, false);   // el segundo falla: se cuenta y se sigue
        Clock clock = Clock.fixed(Instant.parse("2026-12-20T15:00:00Z"), ZoneId.of("America/Lima"));

        new SincronizadorLibros(repo, publicador, clock).alIniciar();

        ArgumentCaptor<LibroEvento> c = ArgumentCaptor.forClass(LibroEvento.class);
        verify(publicador, times(2)).publicar(c.capture());
        assertThat(c.getAllValues()).extracting(LibroEvento::libCodigo).containsExactly(1, 7);
        assertThat(c.getAllValues()).allSatisfy(e -> {
            assertThat(e.tipo()).isEqualTo(LibroEvento.SINCRONIZADO);
            assertThat(e.fecha()).isEqualTo(ahora);
        });
    }
}
