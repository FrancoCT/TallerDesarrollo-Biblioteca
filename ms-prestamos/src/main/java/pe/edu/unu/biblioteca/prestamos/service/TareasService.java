package pe.edu.unu.biblioteca.prestamos.service;

import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.unu.biblioteca.prestamos.client.dto.LibroDto;
import pe.edu.unu.biblioteca.prestamos.dto.LectorDto;
import pe.edu.unu.biblioteca.prestamos.entity.EstadoPrestamo;
import pe.edu.unu.biblioteca.prestamos.entity.Prestamo;
import pe.edu.unu.biblioteca.prestamos.event.EventoNotificacion;
import pe.edu.unu.biblioteca.prestamos.gateway.LibroGateway;
import pe.edu.unu.biblioteca.prestamos.lector.LectorService;
import pe.edu.unu.biblioteca.prestamos.repository.PrestamoRepository;
import pe.edu.unu.biblioteca.prestamos.repository.SancionRepository;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

// Lógica de las tareas programadas: una transacción por elemento (si uno falla, los demás siguen)
@Service
@RequiredArgsConstructor
public class TareasService {

    private final PrestamoRepository prestamoRepository;
    private final SancionRepository sancionRepository;
    private final LectorService lectores;   // copia local: no llama a ms-usuarios
    private final LibroGateway libroGateway;
    private final ApplicationEventPublisher eventos;
    private final Clock clock;

    // RN09: solicitudes que no se recogieron dentro de las 48 h
    @Transactional(readOnly = true)
    public List<Integer> solicitudesPorVencer() {
        return prestamoRepository.findByEstadoAndFechaLimiteRecojoBefore(EstadoPrestamo.SOLICITADO, ahora()).stream()
                .map(Prestamo::getCodigo)
                .toList();
    }

    // RN09, CP-22: EXPIRADO + reponer stock + aviso. Si ms-libros falla, rollback y se reintenta en la próxima hora.
    @Transactional
    public void vencerSolicitud(Integer preCodigo) {
        Prestamo solicitud = prestamoRepository.findById(preCodigo).orElse(null);
        if (solicitud == null || solicitud.getEstado() != EstadoPrestamo.SOLICITADO) {
            return;   // ya fue entregada, cancelada o vencida por otra ejecución
        }
        LectorDto lector = lectores.obtenerPorId(solicitud.getUsuCodigo());
        LibroDto libro = libroGateway.obtenerPorId(solicitud.getLibCodigo());

        solicitud.setEstado(EstadoPrestamo.EXPIRADO);
        prestamoRepository.saveAndFlush(solicitud);
        libroGateway.reponerStock(solicitud.getLibCodigo());   // al final: si falla, se deshace el cambio de estado

        eventos.publishEvent(EventoNotificacion.solicitudVencida(solicitud, lector, libro.titulo(), ahora()));
    }

    // RF11: préstamos activos que vencen mañana
    @Transactional(readOnly = true)
    public List<Integer> prestamosQueVencenManana() {
        return prestamoRepository.findByEstadoAndFechaVencimiento(EstadoPrestamo.ACTIVO, LocalDate.now(clock).plusDays(1))
                .stream()
                .map(Prestamo::getCodigo)
                .toList();
    }

    // RF11: recordatorio de vencimiento (eventoId determinístico: una segunda ejecución no duplica el correo)
    @Transactional
    public void recordarVencimiento(Integer preCodigo) {
        Prestamo prestamo = prestamoRepository.findById(preCodigo).orElse(null);
        if (prestamo == null || prestamo.getEstado() != EstadoPrestamo.ACTIVO) {
            return;
        }
        LectorDto lector = lectores.obtenerPorId(prestamo.getUsuCodigo());
        LibroDto libro = libroGateway.obtenerPorId(prestamo.getLibCodigo());
        eventos.publishEvent(EventoNotificacion.prestamoPorVencer(prestamo, lector, libro.titulo(), ahora()));
    }

    // Orden de datos: sanciones con SanFechaFin <= hoy pasan a CUMPLIDA (RN05 se sigue decidiendo por fecha)
    @Transactional
    public int marcarSancionesCumplidas() {
        return sancionRepository.marcarCumplidas(LocalDate.now(clock));
    }

    private LocalDateTime ahora() {
        return LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS);
    }
}
