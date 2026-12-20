package pe.edu.unu.biblioteca.prestamos.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import pe.edu.unu.biblioteca.prestamos.entity.EstadoReserva;
import pe.edu.unu.biblioteca.prestamos.entity.Reserva;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface ReservaRepository extends JpaRepository<Reserva, Integer> {

    // RN01: las reservas PENDIENTES cuentan dentro del límite
    long countByUsuCodigoAndEstado(Integer usuCodigo, EstadoReserva estado);

    // RN06: ¿ya tiene una reserva PENDIENTE de ese libro?
    boolean existsByUsuCodigoAndLibCodigoAndEstado(Integer usuCodigo, Integer libCodigo, EstadoReserva estado);

    // CU-12: buscar reserva por su código (R-000123)
    Optional<Reserva> findByNumero(String numero);

    // Mis reservas
    List<Reserva> findByUsuCodigoOrderByFechaReservaDesc(Integer usuCodigo);

    // Tarea cada hora (RN09): reservas PENDIENTES con el plazo vencido
    List<Reserva> findByEstadoAndFechaLimiteBefore(EstadoReserva estado, LocalDateTime limite);

    // Para generar el código visible R-000123
    @Query("select coalesce(max(r.codigo), 0) from Reserva r")
    Integer maxCodigo();
}
