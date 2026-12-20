package pe.edu.unu.biblioteca.prestamos.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.edu.unu.biblioteca.prestamos.entity.EstadoEvento;
import pe.edu.unu.biblioteca.prestamos.entity.EventoSalida;

import java.util.List;
import java.util.Optional;

public interface EventoSalidaRepository extends JpaRepository<EventoSalida, Integer> {

    // Reintento del outbox: los 50 pendientes más antiguos
    List<EventoSalida> findTop50ByEstadoOrderByFechaCreacionAsc(EstadoEvento estado);

    // Idempotencia: el mismo eventoId no se registra dos veces
    boolean existsByEventoId(String eventoId);

    Optional<EventoSalida> findByEventoId(String eventoId);
}
