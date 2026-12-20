package pe.edu.unu.biblioteca.prestamos.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import pe.edu.unu.biblioteca.prestamos.client.dto.LibroDto;
import pe.edu.unu.biblioteca.prestamos.client.dto.UsuarioDto;
import pe.edu.unu.biblioteca.prestamos.entity.EstadoPrestamo;
import pe.edu.unu.biblioteca.prestamos.entity.EstadoReserva;
import pe.edu.unu.biblioteca.prestamos.exception.ReglaNegocioException;
import pe.edu.unu.biblioteca.prestamos.repository.PrestamoRepository;
import pe.edu.unu.biblioteca.prestamos.repository.ReservaRepository;
import pe.edu.unu.biblioteca.prestamos.repository.SancionRepository;

import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

// Validaciones compartidas por préstamos y reservas
@Component
@RequiredArgsConstructor
public class ValidadorLector {

    public static final DateTimeFormatter FORMATO_FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final PrestamoRepository prestamoRepository;
    private final SancionRepository sancionRepository;
    private final ReservaRepository reservaRepository;
    private final Clock clock;

    // RN05 + RN04: es lector, está activo, sin sanción vigente y sin préstamos vencidos
    public void validarHabilitado(UsuarioDto lector) {
        if (!lector.esLector()) {
            throw new ReglaNegocioException("LECTOR_INVALIDO", "El usuario no es un lector (alumno o docente)");
        }
        if (!Boolean.TRUE.equals(lector.estado())) {
            throw new ReglaNegocioException("RN05", "El lector está desactivado");
        }
        LocalDate hoy = LocalDate.now(clock);
        sancionRepository.findFirstByUsuCodigoAndFechaFinAfterOrderByFechaFinDesc(lector.usuCodigo(), hoy)
                .ifPresent(s -> {
                    throw new ReglaNegocioException("RN05", "Sanción vigente hasta "
                            + s.getFechaFin().minusDays(1).format(FORMATO_FECHA)
                            + "; podrá recibir préstamos desde el " + s.getFechaFin().format(FORMATO_FECHA));
                });
        if (prestamoRepository.existsByUsuCodigoAndEstadoAndFechaVencimientoBefore(
                lector.usuCodigo(), EstadoPrestamo.ACTIVO, hoy)) {
            throw new ReglaNegocioException("RN04", "Tiene préstamos vencidos: el lector debe devolverlos antes de recibir otro libro");
        }
    }

    // RN01: préstamos activos + reservas pendientes < límite
    public void validarLimite(UsuarioDto lector) {
        int limite = ReglasPrestamo.limitePrestamos(lector);
        long ocupados = prestamoRepository.countByUsuCodigoAndEstado(lector.usuCodigo(), EstadoPrestamo.ACTIVO)
                + reservaRepository.countByUsuCodigoAndEstado(lector.usuCodigo(), EstadoReserva.PENDIENTE);
        if (ocupados >= limite) {
            throw new ReglaNegocioException("RN01",
                    "El lector alcanzó el máximo de " + limite + " préstamos simultáneos");
        }
    }

    // RN06: sin préstamo activo ni reserva pendiente del mismo libro
    public void validarSinDuplicado(Integer usuCodigo, Integer libCodigo) {
        if (prestamoRepository.existsByUsuCodigoAndLibCodigoAndEstado(usuCodigo, libCodigo, EstadoPrestamo.ACTIVO)) {
            throw new ReglaNegocioException("RN06", "Ya tiene este libro en préstamo");
        }
        if (reservaRepository.existsByUsuCodigoAndLibCodigoAndEstado(usuCodigo, libCodigo, EstadoReserva.PENDIENTE)) {
            throw new ReglaNegocioException("RN06", "Ya tiene una reserva pendiente de este libro");
        }
    }

    // RN03: libro activo con stock disponible
    public void validarLibroDisponible(LibroDto libro, String mensajeSinStock) {
        if (!Boolean.TRUE.equals(libro.estado())) {
            throw new ReglaNegocioException("RN03", "Libro no disponible: está dado de baja");
        }
        if (libro.stockDisponible() == null || libro.stockDisponible() <= 0) {
            throw new ReglaNegocioException("RN03", mensajeSinStock);
        }
    }
}
