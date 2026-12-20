package pe.edu.unu.biblioteca.prestamos.event;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import pe.edu.unu.biblioteca.prestamos.config.SchedulingConfig;
import pe.edu.unu.biblioteca.prestamos.entity.EstadoEvento;
import pe.edu.unu.biblioteca.prestamos.entity.EventoSalida;
import pe.edu.unu.biblioteca.prestamos.repository.EventoSalidaRepository;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

// 1) BEFORE_COMMIT: guarda el evento en EventoSalida dentro de la MISMA transacción del negocio.
//    Si la operación hace rollback, el evento tampoco existe (no se avisa algo que no se guardó).
// 2) AFTER_COMMIT: intenta enviarlo de inmediato (en otro hilo, RNF02); si falla, queda PENDIENTE para la tarea de reintento.
@Component
@RequiredArgsConstructor
public class RegistroEventosListener {

    private final EventoSalidaRepository repositorio;
    private final PublicadorEventos publicador;
    private final JsonMapper json;
    private final Clock clock;

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void guardar(EventoNotificacion evento) {
        if (repositorio.existsByEventoId(evento.eventoId())) {
            return;   // idempotencia: mismo eventoId ya registrado (ej. tarea repetida)
        }
        EventoSalida e = new EventoSalida();
        e.setEventoId(evento.eventoId());
        e.setTipo(evento.tipo().name());
        e.setRoutingKey(evento.tipo().getRoutingKey());
        e.setPayload(json.writeValueAsString(evento));
        e.setEstado(EstadoEvento.PENDIENTE);
        e.setIntentos(0);
        e.setFechaCreacion(LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS));
        repositorio.save(e);
    }

    @Async(SchedulingConfig.EJECUTOR_EVENTOS)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void enviar(EventoNotificacion evento) {
        publicador.enviarPendiente(evento.eventoId());
    }
}
