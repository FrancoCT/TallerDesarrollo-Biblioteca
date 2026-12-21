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
import pe.edu.unu.biblioteca.prestamos.dto.RecojoResponse;
import pe.edu.unu.biblioteca.prestamos.dto.SolicitudResponse;
import pe.edu.unu.biblioteca.prestamos.entity.EstadoPrestamo;
import pe.edu.unu.biblioteca.prestamos.entity.Prestamo;
import pe.edu.unu.biblioteca.prestamos.entity.Sancion;
import pe.edu.unu.biblioteca.prestamos.event.EventoNotificacion;
import pe.edu.unu.biblioteca.prestamos.exception.AccesoDenegadoException;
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

// Un solo flujo (rediseño, fase 4): el lector solicita -> el bibliotecario entrega -> el lector devuelve.
// El bibliotecario ya no registra préstamos por su cuenta: solo entrega lo que el lector pidió.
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

    // CU-11: el lector solicita un libro desde el portal; se aparta un ejemplar por 48 h (RN01, RN03–RN06, RN09)
    @Transactional
    public SolicitudResponse solicitar(Integer usuCodigoLector, String isbn) {
        LectorDto lector = lectores.obtenerPorId(usuCodigoLector);
        LibroDto libro = libroGateway.obtenerPorIsbn(isbn);

        validador.validarHabilitado(lector);
        validador.validarLimite(lector);
        validador.validarSinDuplicado(lector.usuCodigo(), libro.libCodigo());
        validador.validarLibroDisponible(libro);

        libroGateway.descontarStock(libro.libCodigo());   // RN03: 409 si otro tomó el último ejemplar

        LocalDateTime ahora = ahora();
        Prestamo solicitud = new Prestamo();
        solicitud.setCodigoRecojo(String.format("R-%06d", prestamoRepository.ultimoNumeroRecojo() + 1));
        solicitud.setUsuCodigo(lector.usuCodigo());
        solicitud.setLibCodigo(libro.libCodigo());
        solicitud.setFechaSolicitud(ahora);
        solicitud.setFechaLimiteRecojo(ahora.plusHours(ReglasPrestamo.HORAS_PARA_RECOGER));
        solicitud.setEstado(EstadoPrestamo.SOLICITADO);
        try {
            solicitud = prestamoRepository.saveAndFlush(solicitud);
        } catch (RuntimeException e) {
            log.error("Falló el guardado de la solicitud; se repone el stock del libro {}", libro.libCodigo(), e);
            libroGateway.reponerStock(libro.libCodigo());   // compensación
            if (e instanceof DataIntegrityViolationException) {
                // Dos clics a la vez: el índice único de la BD frena el duplicado (RN06) o el código repetido
                throw new ReglaNegocioException("SOLICITUD_DUPLICADA",
                        "No se pudo registrar la solicitud, intente nuevamente");
            }
            throw e;
        }

        eventos.publishEvent(EventoNotificacion.solicitudRegistrada(solicitud, lector, libro.titulo(), ahora));
        return SolicitudResponse.de(solicitud, libro);
    }

    // El lector cancela su solicitud mientras no la recoja: se repone el stock
    @Transactional
    public void cancelar(Integer preCodigo, Integer usuCodigoLector) {
        Prestamo solicitud = buscar(preCodigo);
        if (!solicitud.getUsuCodigo().equals(usuCodigoLector)) {
            throw new AccesoDenegadoException("PRESTAMO_AJENO", "La solicitud no pertenece al lector");
        }
        if (solicitud.getEstado() != EstadoPrestamo.SOLICITADO) {
            throw new ReglaNegocioException("SOLICITUD_NO_PENDIENTE", "La solicitud está " + solicitud.getEstado());
        }
        solicitud.setEstado(EstadoPrestamo.CANCELADO);
        prestamoRepository.saveAndFlush(solicitud);
        libroGateway.reponerStock(solicitud.getLibCodigo());   // si falla -> 503 y rollback
    }

    // CU-12 (pasos 1–3): el bibliotecario busca por código de recojo para verificar la identidad
    @Transactional(readOnly = true)
    public RecojoResponse buscarPorCodigoRecojo(String codigoRecojo) {
        Prestamo p = prestamoRepository.findByCodigoRecojo(codigoRecojo)
                .orElseThrow(() -> new RecursoNoEncontradoException("SOLICITUD_NO_ENCONTRADA",
                        "No existe la solicitud " + codigoRecojo));
        LectorDto lector = lectores.obtenerPorId(p.getUsuCodigo());
        LibroDto libro = libroGateway.obtenerPorId(p.getLibCodigo());
        return new RecojoResponse(p.getCodigo(), p.getCodigoRecojo(), p.getEstado().name(), p.getFechaLimiteRecojo(),
                puedeEntregarse(p, ahora()), lector.usuCodigo(), lector.nombres(), lector.apellidos(),
                lector.codigoUniversitario(), lector.dni(), libro.libCodigo(), libro.titulo(), libro.ubicacion());
    }

    // CU-12: entrega en el mostrador. La solicitud pasa a préstamo ACTIVO; el stock ya se descontó al solicitar (RN10)
    @Transactional
    public PrestamoResponse entregar(Integer preCodigo, String documentoPresentado, Integer usuCodigoBibliotecario) {
        Prestamo prestamo = buscar(preCodigo);
        if (prestamo.getEstado() != EstadoPrestamo.SOLICITADO) {
            throw new ReglaNegocioException("RN10", "La solicitud está " + prestamo.getEstado() + " y no se puede entregar");
        }
        LocalDateTime ahora = ahora();
        if (!puedeEntregarse(prestamo, ahora)) {
            throw new ReglaNegocioException("RN09", "El plazo para recoger venció el "
                    + prestamo.getFechaLimiteRecojo().toLocalDate().format(ValidadorLector.FORMATO_FECHA));
        }
        LectorDto lector = lectores.obtenerPorId(prestamo.getUsuCodigo());
        if (!documentoPresentado.equals(lector.dni()) && !documentoPresentado.equals(lector.codigoUniversitario())) {
            throw new ReglaNegocioException("RN10", "El documento presentado no coincide con el lector de la solicitud");
        }
        validador.validarHabilitado(lector);   // vuelve a verificar RN04 y RN05 al momento de entregar
        LibroDto libro = libroGateway.obtenerPorId(prestamo.getLibCodigo());

        prestamo.setEstado(EstadoPrestamo.ACTIVO);
        prestamo.setUsuCodigoBibliotecario(usuCodigoBibliotecario);
        prestamo.setFechaPrestamo(ahora);
        prestamo.setFechaVencimiento(ahora.toLocalDate().plusDays(ReglasPrestamo.diasPlazo(lector)));   // RN02
        prestamoRepository.saveAndFlush(prestamo);

        eventos.publishEvent(EventoNotificacion.prestamoRegistrado(prestamo, lector, libro.titulo(), ahora));
        return PrestamoResponse.de(prestamo, lector, libro.titulo(), null);
    }

    // CU-07: devolución con cálculo de retraso y sanción (RN07)
    @Transactional
    public PrestamoResponse registrarDevolucion(Integer preCodigo) {
        Prestamo prestamo = buscar(preCodigo);
        if (prestamo.getEstado() != EstadoPrestamo.ACTIVO) {
            throw new ReglaNegocioException("PRESTAMO_NO_ACTIVO",
                    "El préstamo " + preCodigo + " está " + prestamo.getEstado() + " y no se puede devolver");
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

    private boolean puedeEntregarse(Prestamo p, LocalDateTime ahora) {
        return p.getEstado() == EstadoPrestamo.SOLICITADO && !ahora.isAfter(p.getFechaLimiteRecojo());
    }

    private Prestamo buscar(Integer preCodigo) {
        return prestamoRepository.findById(preCodigo)
                .orElseThrow(() -> new RecursoNoEncontradoException("PRESTAMO_NO_ENCONTRADO",
                        "No existe el préstamo " + preCodigo));
    }

    private LocalDateTime ahora() {
        return LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS);
    }
}
