package pe.edu.unu.biblioteca.prestamos.event;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import pe.edu.unu.biblioteca.prestamos.entity.EstadoEvento;
import pe.edu.unu.biblioteca.prestamos.entity.EventoSalida;
import pe.edu.unu.biblioteca.prestamos.kafka.EspejoKafka;
import pe.edu.unu.biblioteca.prestamos.repository.EventoSalidaRepository;

import java.net.ConnectException;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PublicadorEventosTest {

    static final ZoneId LIMA = ZoneId.of("America/Lima");
    static final LocalDateTime AHORA = LocalDateTime.of(2026, 10, 10, 10, 0);

    @Mock EventoSalidaRepository repositorio;
    @Mock RabbitTemplate rabbitTemplate;
    @Mock PlatformTransactionManager transactionManager;
    @Mock EspejoKafka kafka;

    PublicadorEventos publicador;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(AHORA.atZone(LIMA).toInstant(), LIMA);
        publicador = new PublicadorEventos(repositorio, rabbitTemplate, new TransactionTemplate(transactionManager),
                clock, "biblioteca.eventos", 5, kafka);
    }

    private EventoSalida pendiente(int codigo, String eventoId) {
        EventoSalida e = new EventoSalida();
        e.setCodigo(codigo);
        e.setEventoId(eventoId);
        e.setTipo("PRESTAMO_REGISTRADO");
        e.setRoutingKey("prestamo.registrado");
        e.setPayload("{\"eventoId\":\"" + eventoId + "\",\"nombreLector\":\"Ana Ríos\"}");
        e.setEstado(EstadoEvento.PENDIENTE);
        e.setIntentos(0);
        e.setFechaCreacion(AHORA.minusMinutes(1));
        return e;
    }

    private void registrar(EventoSalida e) {
        when(repositorio.findByEventoId(e.getEventoId())).thenReturn(Optional.of(e));
        when(repositorio.findById(e.getCodigo())).thenReturn(Optional.of(e));
    }

    // El RabbitTemplate simulado completa la confirmación como lo haría el broker
    private void brokerResponde(boolean ack) {
        doAnswer(inv -> {
            CorrelationData cd = inv.getArgument(3);
            cd.getFuture().complete(new CorrelationData.Confirm(ack, ack ? null : "cola llena"));
            return null;
        }).when(rabbitTemplate).send(anyString(), anyString(), any(Message.class), any(CorrelationData.class));
    }

    @Test
    void conAckQuedaEnviadoConFecha() {
        EventoSalida e = pendiente(1, "id-1");
        registrar(e);
        brokerResponde(true);

        publicador.enviarPendiente("id-1");

        assertThat(e.getEstado()).isEqualTo(EstadoEvento.ENVIADO);
        assertThat(e.getFechaEnvio()).isEqualTo(AHORA);
        ArgumentCaptor<Message> mensaje = ArgumentCaptor.forClass(Message.class);
        verify(rabbitTemplate).send(eq("biblioteca.eventos"), eq("prestamo.registrado"), mensaje.capture(),
                any(CorrelationData.class));
        assertThat(mensaje.getValue().getMessageProperties().getMessageId()).isEqualTo("id-1");
        assertThat(mensaje.getValue().getMessageProperties().getContentType()).isEqualTo("application/json");
        assertThat(mensaje.getValue().getMessageProperties().<String>getHeader("tipo")).isEqualTo("PRESTAMO_REGISTRADO");
        assertThat(new String(mensaje.getValue().getBody(), StandardCharsets.UTF_8)).contains("Ana Ríos");
        verify(kafka).publicar(e.getPayload());   // actividad 5: confirmado por RabbitMQ -> copia en Kafka
    }

    @Test
    void conNackSiguePendienteConIntentoYError() {
        EventoSalida e = pendiente(2, "id-2");
        registrar(e);
        brokerResponde(false);

        publicador.enviarPendiente("id-2");

        assertThat(e.getEstado()).isEqualTo(EstadoEvento.PENDIENTE);
        assertThat(e.getIntentos()).isEqualTo(1);
        assertThat(e.getUltimoError()).contains("nack").contains("cola llena");
        assertThat(e.getFechaEnvio()).isNull();
        verifyNoInteractions(kafka);   // sin confirmación no se copia: se copiará cuando el reintento funcione
    }

    @Test
    void conRabbitCaidoSiguePendienteYNoLanza() {   // CP-15
        EventoSalida e = pendiente(3, "id-3");
        registrar(e);
        doThrow(new AmqpConnectException(new ConnectException("Connection refused")))
                .when(rabbitTemplate).send(anyString(), anyString(), any(Message.class), any(CorrelationData.class));

        assertThatCode(() -> publicador.enviarPendiente("id-3")).doesNotThrowAnyException();

        assertThat(e.getEstado()).isEqualTo(EstadoEvento.PENDIENTE);
        assertThat(e.getIntentos()).isEqualTo(1);
        assertThat(e.getUltimoError()).startsWith("AmqpConnectException");
    }

    @Test
    void elErrorSeRecortaA300Caracteres() {
        EventoSalida e = pendiente(4, "id-4");
        registrar(e);
        doThrow(new AmqpConnectException(new ConnectException("x".repeat(500))))
                .when(rabbitTemplate).send(anyString(), anyString(), any(Message.class), any(CorrelationData.class));

        publicador.enviarPendiente("id-4");

        assertThat(e.getUltimoError()).hasSize(300);
    }

    @Test
    void unEventoYaEnviadoNoSeReenvia() {
        EventoSalida e = pendiente(5, "id-5");
        e.setEstado(EstadoEvento.ENVIADO);
        when(repositorio.findByEventoId("id-5")).thenReturn(Optional.of(e));

        publicador.enviarPendiente("id-5");

        verifyNoInteractions(rabbitTemplate);
    }

    @Test
    void reenviarPendientesProcesaTodos() {
        EventoSalida a = pendiente(6, "id-6");
        EventoSalida b = pendiente(7, "id-7");
        registrar(a);
        registrar(b);
        when(repositorio.findTop50ByEstadoOrderByFechaCreacionAsc(EstadoEvento.PENDIENTE)).thenReturn(List.of(a, b));
        brokerResponde(true);

        publicador.reenviarPendientes();

        assertThat(a.getEstado()).isEqualTo(EstadoEvento.ENVIADO);
        assertThat(b.getEstado()).isEqualTo(EstadoEvento.ENVIADO);
        verify(rabbitTemplate, times(2)).send(anyString(), anyString(), any(Message.class), any(CorrelationData.class));
    }
}
