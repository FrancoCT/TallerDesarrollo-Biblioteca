package pe.edu.unu.biblioteca.prestamos.service;

import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.unu.biblioteca.prestamos.dto.LectorDto;
import pe.edu.unu.biblioteca.prestamos.entity.EstadoPrestamo;
import pe.edu.unu.biblioteca.prestamos.entity.Prestamo;
import pe.edu.unu.biblioteca.prestamos.event.EventoNotificacion;
import pe.edu.unu.biblioteca.prestamos.lector.LectorService;
import pe.edu.unu.biblioteca.prestamos.libro.LibroCopiaService;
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
    private final LibroCopiaService libros;   // copia local: no llama a ms-libros
    private final ApplicationEventPublisher eventos;
    private final Clock clock;

    // RN09: solicitudes que no se recogieron dentro de las 48 h
    @Transactional(readOnly = true)
    public List<Integer> solicitudesPorVencer() {
        return prestamoRepository.findByEstadoAndFechaLimiteRecojoBefore(EstadoPrestamo.SOLICITADO, ahora()).stream()
                .map(Prestamo::getCodigo)
                .toList();
    }

    // RN09, CP-22: EXPIRADO (el ejemplar queda libre) + aviso al lector y a ms-libros
    @Transactional
    public void vencerSolicitud(Integer preCodigo) {
        Prestamo solicitud = prestamoRepository.findById(preCodigo).orElse(null);
        if (solicitud == null || solicitud.getEstado() != EstadoPrestamo.SOLICITADO) {
            return;   // ya fue entregada, cancelada o vencida por otra ejecución
        }
        LectorDto lector = lectores.obtenerPorId(solicitud.getUsuCodigo());
        String titulo = libros.obtenerPorId(solicitud.getLibCodigo()).getTitulo();

        solicitud.setEstado(EstadoPrestamo.EXPIRADO);
        prestamoRepository.saveAndFlush(solicitud);
        libros.avisarCambio(solicitud.getLibCodigo());

        eventos.publishEvent(EventoNotificacion.solicitudVencida(solicitud, lector, titulo, ahora()));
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
        String titulo = libros.obtenerPorId(prestamo.getLibCodigo()).getTitulo();
        eventos.publishEvent(EventoNotificacion.prestamoPorVencer(prestamo, lector, titulo, ahora()));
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
