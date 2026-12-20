package pe.edu.unu.biblioteca.prestamos.event;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pe.edu.unu.biblioteca.prestamos.entity.EstadoEvento;
import pe.edu.unu.biblioteca.prestamos.entity.EventoSalida;
import pe.edu.unu.biblioteca.prestamos.repository.EventoSalidaRepository;
import tools.jackson.databind.json.JsonMapper;

import java.time.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RegistroEventosListenerTest {

    static final ZoneId LIMA = ZoneId.of("America/Lima");
    static final LocalDateTime AHORA = LocalDateTime.of(2026, 10, 10, 10, 0, 30);

    @Mock EventoSalidaRepository repositorio;
    @Mock PublicadorEventos publicador;

    RegistroEventosListener listener;

    // Evento de préstamo registrado con los campos que no aplican en null
    final EventoNotificacion evento = new EventoNotificacion("6f1c2b1e-0000-4000-8000-000000000001",
            TipoEvento.PRESTAMO_REGISTRADO, AHORA, 2, "ana@gmail.com", "Ana Ríos", 100, null,
            "Clean Code", LocalDate.of(2026, 10, 17), null, null, null);

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(AHORA.plusNanos(123_000_000).atZone(LIMA).toInstant(), LIMA);
        listener = new RegistroEventosListener(repositorio, publicador, JsonMapper.builder().build(), clock);
    }

    @Test
    void guardarCreaElRegistroPendienteConElJson() {
        when(repositorio.existsByEventoId(evento.eventoId())).thenReturn(false);

        listener.guardar(evento);

        ArgumentCaptor<EventoSalida> captor = ArgumentCaptor.forClass(EventoSalida.class);
        verify(repositorio).save(captor.capture());
        EventoSalida e = captor.getValue();
        assertThat(e.getEstado()).isEqualTo(EstadoEvento.PENDIENTE);
        assertThat(e.getIntentos()).isZero();
        assertThat(e.getTipo()).isEqualTo("PRESTAMO_REGISTRADO");
        assertThat(e.getRoutingKey()).isEqualTo("prestamo.registrado");
        assertThat(e.getFechaCreacion()).isEqualTo(AHORA);   // truncada a segundos
        assertThat(e.getPayload())
                .contains("\"eventoId\":\"6f1c2b1e-0000-4000-8000-000000000001\"")
                .contains("\"tipo\":\"PRESTAMO_REGISTRADO\"")
                .contains("\"fecha\":\"2026-10-10T10:00:30\"")
                .contains("\"fechaVencimiento\":\"2026-10-17\"")
                .contains("\"resNumero\":null");
    }

    @Test
    void siElEventoIdYaExisteNoSeGuardaOtraVez() {   // RNF09: idempotencia
        when(repositorio.existsByEventoId(evento.eventoId())).thenReturn(true);

        listener.guardar(evento);

        verify(repositorio, never()).save(any());
    }

    @Test
    void enviarDelegaEnElPublicador() {
        listener.enviar(evento);

        verify(publicador).enviarPendiente(evento.eventoId());
    }
}
