package pe.edu.unu.biblioteca.prestamos.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.unu.biblioteca.prestamos.client.dto.LibroDto;
import pe.edu.unu.biblioteca.prestamos.dto.LectorDto;
import pe.edu.unu.biblioteca.prestamos.dto.PrestamoResponse;
import pe.edu.unu.biblioteca.prestamos.entity.EstadoPrestamo;
import pe.edu.unu.biblioteca.prestamos.entity.Prestamo;
import pe.edu.unu.biblioteca.prestamos.entity.Sancion;
import pe.edu.unu.biblioteca.prestamos.event.EventoNotificacion;
import pe.edu.unu.biblioteca.prestamos.exception.RecursoNoEncontradoException;
import pe.edu.unu.biblioteca.prestamos.exception.ReglaNegocioException;
import pe.edu.unu.biblioteca.prestamos.gateway.LibroGateway;
import pe.edu.unu.biblioteca.prestamos.lector.LectorService;
import pe.edu.unu.biblioteca.prestamos.repository.PrestamoRepository;
import pe.edu.unu.biblioteca.prestamos.repository.SancionRepository;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class PrestamoService {

    private final PrestamoRepository prestamoRepository;
    private final SancionRepository sancionRepository;
    private final LectorService lectores;   // copia local: no llama a ms-usuarios
    private final LibroGateway libroGateway;
    private final ValidadorLector validador;
    private final ApplicationEventPublisher eventos;
    private final Clock clock;

    // CU-06: préstamo directo en mostrador (RN01–RN06)
    @Transactional
    public PrestamoResponse registrarPrestamo(String codigoUniversitario, String isbn, Integer usuCodigoBibliotecario) {
        LectorDto lector = lectores.obtenerPorCodigo(codigoUniversitario);   // 404 (copia local)
        LibroDto libro = libroGateway.obtenerPorIsbn(isbn);                          // 404 / 503

        validador.validarHabilitado(lector);                                         // RN04, RN05
        validador.validarLimite(lector);                                             // RN01
        validador.validarSinDuplicado(lector.usuCodigo(), libro.libCodigo());        // RN06
        validador.validarLibroDisponible(libro, "Libro no disponible: no tiene ejemplares disponibles");   // RN03

        libroGateway.descontarStock(libro.libCodigo());   // RN03: 409 si otro tomó el último ejemplar (CP-13)

        Prestamo prestamo;
        try {
            prestamo = prestamoRepository.saveAndFlush(
                    ReglasPrestamo.nuevoPrestamo(lector, libro.libCodigo(), usuCodigoBibliotecario, ahora()));
        } catch (RuntimeException e) {
            log.error("Falló el guardado del préstamo; se repone el stock del libro {}", libro.libCodigo(), e);
            libroGateway.reponerStock(libro.libCodigo());   // compensación
            if (e instanceof DataIntegrityViolationException) {
                throw new ReglaNegocioException("RN06", "Ya tiene este libro en préstamo");
            }
            throw e;
        }

        eventos.publishEvent(EventoNotificacion.prestamoRegistrado(prestamo, lector, libro.titulo(), ahora()));
        return PrestamoResponse.de(prestamo, lector, libro.titulo(), null);
    }

    // CU-07: devolución con cálculo de retraso y sanción (RN07)
    @Transactional
    public PrestamoResponse registrarDevolucion(Integer preCodigo) {
        Prestamo prestamo = prestamoRepository.findById(preCodigo)
                .orElseThrow(() -> new RecursoNoEncontradoException("PRESTAMO_NO_ENCONTRADO",
                        "No existe el préstamo " + preCodigo));
        if (prestamo.getEstado() != EstadoPrestamo.ACTIVO) {
            throw new ReglaNegocioException("PRESTAMO_YA_DEVUELTO", "El préstamo " + preCodigo + " ya fue devuelto");
        }

        LectorDto lector = lectores.obtenerPorId(prestamo.getUsuCodigo());   // copia local
        LibroDto libro = libroGateway.obtenerPorId(prestamo.getLibCodigo());

        LocalDateTime ahora = ahora();
        LocalDate hoy = ahora.toLocalDate();
        int diasRetraso = (int) Math.max(0, ChronoUnit.DAYS.between(prestamo.getFechaVencimiento(), hoy));

        prestamo.setFechaDevolucion(ahora);
        prestamo.setDiasRetraso((short) diasRetraso);
        prestamo.setEstado(diasRetraso > 0 ? EstadoPrestamo.DEVUELTO_CON_RETRASO : EstadoPrestamo.DEVUELTO);
        prestamoRepository.saveAndFlush(prestamo);

        Sancion sancion = null;
        if (diasRetraso > 0) {   // RN07
            sancion = new Sancion();
            sancion.setPrestamo(prestamo);
            sancion.setUsuCodigo(prestamo.getUsuCodigo());
            sancion.setFechaInicio(hoy);
            sancion.setFechaFin(hoy.plusDays(diasRetraso));
            sancion.setMotivo("Devolución con " + diasRetraso + " día(s) de retraso del préstamo " + preCodigo);
            sancionRepository.saveAndFlush(sancion);
        }

        // Si ms-libros no responde se lanza 503 y @Transactional deshace todo (RNF07)
        libroGateway.reponerStock(prestamo.getLibCodigo());

        eventos.publishEvent(EventoNotificacion.devolucionRegistrada(prestamo, lector, libro.titulo(), ahora));
        if (sancion != null) {
            eventos.publishEvent(EventoNotificacion.sancionGenerada(prestamo, sancion, lector, libro.titulo(), ahora));
        }
        return PrestamoResponse.de(prestamo, lector, libro.titulo(), sancion == null ? null : sancion.getFechaFin());
    }

    private LocalDateTime ahora() {
        return LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS);
    }
}
