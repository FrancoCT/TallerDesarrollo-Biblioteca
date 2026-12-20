package pe.edu.unu.biblioteca.prestamos.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.unu.biblioteca.prestamos.client.dto.LibroDto;
import pe.edu.unu.biblioteca.prestamos.client.dto.UsuarioDto;
import pe.edu.unu.biblioteca.prestamos.dto.PrestamoResponse;
import pe.edu.unu.biblioteca.prestamos.dto.ReservaDetalleResponse;
import pe.edu.unu.biblioteca.prestamos.dto.ReservaResponse;
import pe.edu.unu.biblioteca.prestamos.entity.EstadoReserva;
import pe.edu.unu.biblioteca.prestamos.entity.Prestamo;
import pe.edu.unu.biblioteca.prestamos.entity.Reserva;
import pe.edu.unu.biblioteca.prestamos.event.EventoNotificacion;
import pe.edu.unu.biblioteca.prestamos.exception.AccesoDenegadoException;
import pe.edu.unu.biblioteca.prestamos.exception.RecursoNoEncontradoException;
import pe.edu.unu.biblioteca.prestamos.exception.ReglaNegocioException;
import pe.edu.unu.biblioteca.prestamos.gateway.LibroGateway;
import pe.edu.unu.biblioteca.prestamos.gateway.UsuarioGateway;
import pe.edu.unu.biblioteca.prestamos.repository.PrestamoRepository;
import pe.edu.unu.biblioteca.prestamos.repository.ReservaRepository;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReservaService {

    public static final int HORAS_PARA_RECOGER = 48;   // RN09

    private final ReservaRepository reservaRepository;
    private final PrestamoRepository prestamoRepository;
    private final UsuarioGateway usuarioGateway;
    private final LibroGateway libroGateway;
    private final ValidadorLector validador;
    private final ApplicationEventPublisher eventos;
    private final Clock clock;

    // CU-11: el lector reserva en línea (RN01, RN03, RN04, RN05, RN06, RN09)
    @Transactional
    public ReservaResponse reservar(Integer usuCodigoLector, String isbn) {
        UsuarioDto lector = usuarioGateway.obtenerPorId(usuCodigoLector);
        LibroDto libro = libroGateway.obtenerPorIsbn(isbn);

        validador.validarHabilitado(lector);
        validador.validarLimite(lector);
        validador.validarSinDuplicado(lector.usuCodigo(), libro.libCodigo());
        validador.validarLibroDisponible(libro, "No hay ejemplares disponibles para reservar");

        try {
            libroGateway.descontarStock(libro.libCodigo());   // se aparta el ejemplar
        } catch (ReglaNegocioException e) {
            // Otra operación tomó el último ejemplar entre la consulta y el descuento (CU-11)
            if ("RN03".equals(e.getCodigo())) {
                throw new ReglaNegocioException("RN03", "No hay ejemplares disponibles para reservar");
            }
            throw e;
        }

        LocalDateTime ahora = ahora();
        Reserva reserva = new Reserva();
        reserva.setNumero(String.format("R-%06d", reservaRepository.maxCodigo() + 1));
        reserva.setUsuCodigo(lector.usuCodigo());
        reserva.setLibCodigo(libro.libCodigo());
        reserva.setFechaReserva(ahora);
        reserva.setFechaLimite(ahora.plusHours(HORAS_PARA_RECOGER));
        reserva.setEstado(EstadoReserva.PENDIENTE);
        try {
            reserva = reservaRepository.saveAndFlush(reserva);
        } catch (RuntimeException e) {
            log.error("Falló el guardado de la reserva; se repone el stock del libro {}", libro.libCodigo(), e);
            libroGateway.reponerStock(libro.libCodigo());   // compensación
            if (e instanceof DataIntegrityViolationException) {
                throw new ReglaNegocioException("RESERVA_DUPLICADA",
                        "No se pudo registrar la reserva (reserva duplicada), intente nuevamente");
            }
            throw e;
        }

        eventos.publishEvent(EventoNotificacion.reservaRegistrada(reserva, lector, libro.titulo(), ahora));
        return ReservaResponse.de(reserva, libro);
    }

    // El lector cancela su reserva PENDIENTE (RN09): se repone el stock
    @Transactional
    public void cancelar(Integer resCodigo, Integer usuCodigoLector) {
        Reserva reserva = buscar(resCodigo);
        if (!reserva.getUsuCodigo().equals(usuCodigoLector)) {
            throw new AccesoDenegadoException("RESERVA_AJENA", "La reserva no pertenece al lector");
        }
        if (reserva.getEstado() != EstadoReserva.PENDIENTE) {
            throw new ReglaNegocioException("RESERVA_NO_PENDIENTE", "La reserva está " + reserva.getEstado());
        }
        reserva.setEstado(EstadoReserva.CANCELADA);
        reservaRepository.saveAndFlush(reserva);
        libroGateway.reponerStock(reserva.getLibCodigo());   // si falla -> 503 y rollback
    }

    // CU-12 (pasos 1–3): datos de la reserva y del lector para verificar su identidad
    @Transactional(readOnly = true)
    public ReservaDetalleResponse buscarPorNumero(String numero) {
        Reserva r = reservaRepository.findByNumero(numero)
                .orElseThrow(() -> new RecursoNoEncontradoException("RESERVA_NO_ENCONTRADA",
                        "No existe la reserva " + numero));
        UsuarioDto lector = usuarioGateway.obtenerPorId(r.getUsuCodigo());
        LibroDto libro = libroGateway.obtenerPorId(r.getLibCodigo());
        boolean vigente = r.getEstado() == EstadoReserva.PENDIENTE && !ahora().isAfter(r.getFechaLimite());
        return new ReservaDetalleResponse(r.getCodigo(), r.getNumero(), r.getEstado().name(), r.getFechaLimite(),
                vigente, lector.usuCodigo(), lector.nombres(), lector.apellidos(), lector.codigoUniversitario(),
                lector.dni(), libro.libCodigo(), libro.titulo(), libro.ubicacion());
    }

    // CU-12: entrega del libro reservado -> crea el préstamo SIN descontar stock (RN10)
    @Transactional
    public PrestamoResponse registrarEntrega(Integer resCodigo, String documentoPresentado, Integer usuCodigoBibliotecario) {
        Reserva reserva = buscar(resCodigo);
        if (reserva.getEstado() != EstadoReserva.PENDIENTE) {
            throw new ReglaNegocioException("RN10",
                    "La reserva está " + reserva.getEstado() + " y no se puede entregar");
        }
        LocalDateTime ahora = ahora();
        if (ahora.isAfter(reserva.getFechaLimite())) {
            throw new ReglaNegocioException("RN09", "La reserva venció el "
                    + reserva.getFechaLimite().toLocalDate().format(ValidadorLector.FORMATO_FECHA));
        }

        UsuarioDto lector = usuarioGateway.obtenerPorId(reserva.getUsuCodigo());   // 503 si no responde (RNF07)
        if (!documentoPresentado.equals(lector.dni()) && !documentoPresentado.equals(lector.codigoUniversitario())) {
            throw new ReglaNegocioException("RN10", "El documento presentado no coincide con el lector de la reserva");
        }
        validador.validarHabilitado(lector);   // vuelve a verificar RN04 y RN05
        LibroDto libro = libroGateway.obtenerPorId(reserva.getLibCodigo());

        Prestamo prestamo = prestamoRepository.saveAndFlush(
                ReglasPrestamo.nuevoPrestamo(lector, reserva.getLibCodigo(), usuCodigoBibliotecario, ahora));

        reserva.setEstado(EstadoReserva.ENTREGADA);
        reserva.setPrestamo(prestamo);
        reserva.setUsuCodigoBibliotecario(usuCodigoBibliotecario);
        reserva.setFechaEntrega(ahora);
        reservaRepository.saveAndFlush(reserva);

        eventos.publishEvent(EventoNotificacion.prestamoRegistrado(prestamo, lector, libro.titulo(), ahora));
        return PrestamoResponse.de(prestamo, lector, libro.titulo(), null);
    }

    private Reserva buscar(Integer resCodigo) {
        return reservaRepository.findById(resCodigo)
                .orElseThrow(() -> new RecursoNoEncontradoException("RESERVA_NO_ENCONTRADA",
                        "No existe la reserva " + resCodigo));
    }

    private LocalDateTime ahora() {
        return LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS);
    }
}
