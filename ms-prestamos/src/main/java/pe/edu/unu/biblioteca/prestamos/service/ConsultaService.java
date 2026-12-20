package pe.edu.unu.biblioteca.prestamos.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.unu.biblioteca.prestamos.dto.LectorDto;
import pe.edu.unu.biblioteca.prestamos.dto.*;
import pe.edu.unu.biblioteca.prestamos.entity.*;
import pe.edu.unu.biblioteca.prestamos.exception.ApiException;
import pe.edu.unu.biblioteca.prestamos.exception.DatoInvalidoException;
import pe.edu.unu.biblioteca.prestamos.gateway.LibroGateway;
import pe.edu.unu.biblioteca.prestamos.lector.LectorService;
import pe.edu.unu.biblioteca.prestamos.repository.PrestamoRepository;
import pe.edu.unu.biblioteca.prestamos.repository.ReservaRepository;
import pe.edu.unu.biblioteca.prestamos.repository.SancionRepository;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ConsultaService {

    private final PrestamoRepository prestamoRepository;
    private final SancionRepository sancionRepository;
    private final ReservaRepository reservaRepository;
    private final LectorService lectores;   // copia local: no llama a ms-usuarios
    private final LibroGateway libroGateway;
    private final Clock clock;

    // CU-03: préstamos, reservas, sanciones y resumen del lector
    public MisPrestamosResponse misPrestamos(Integer usuCodigo) {
        LectorDto lector = lectores.obtenerPorId(usuCodigo);
        LocalDate hoy = LocalDate.now(clock);

        List<Prestamo> prestamos = prestamoRepository.findByUsuCodigoOrderByFechaPrestamoDesc(usuCodigo);
        List<Reserva> reservas = reservaRepository.findByUsuCodigoOrderByFechaReservaDesc(usuCodigo);
        List<Sancion> sanciones = sancionRepository.findByUsuCodigoOrderByFechaInicioDesc(usuCodigo);

        Set<Integer> libros = new HashSet<>();
        prestamos.forEach(p -> libros.add(p.getLibCodigo()));
        reservas.forEach(r -> libros.add(r.getLibCodigo()));
        Map<Integer, String> titulos = titulos(libros);

        List<MisPrestamosResponse.PrestamoItem> itemsPrestamo = prestamos.stream()
                .map(p -> new MisPrestamosResponse.PrestamoItem(p.getCodigo(), p.getLibCodigo(),
                        titulos.get(p.getLibCodigo()), p.getFechaPrestamo(), p.getFechaVencimiento(),
                        p.getFechaDevolucion(), p.getDiasRetraso().intValue(), p.getEstado().name(),
                        esVencido(p, hoy)))
                .toList();
        List<MisPrestamosResponse.ReservaItem> itemsReserva = reservas.stream()
                .map(r -> new MisPrestamosResponse.ReservaItem(r.getCodigo(), r.getNumero(), r.getLibCodigo(),
                        titulos.get(r.getLibCodigo()), r.getFechaReserva(), r.getFechaLimite(), r.getEstado().name()))
                .toList();
        List<MisPrestamosResponse.SancionItem> itemsSancion = sanciones.stream()
                .map(s -> new MisPrestamosResponse.SancionItem(s.getCodigo(),
                        s.getPrestamo() != null ? s.getPrestamo().getCodigo() : null,
                        s.getFechaInicio(), s.getFechaFin(), s.getMotivo(), s.getFechaFin().isAfter(hoy)))
                .toList();

        long activos = prestamos.stream().filter(p -> p.getEstado() == EstadoPrestamo.ACTIVO).count();
        long vencidos = prestamos.stream().filter(p -> esVencido(p, hoy)).count();
        long pendientes = reservas.stream().filter(r -> r.getEstado() == EstadoReserva.PENDIENTE).count();
        LocalDate habilitadoDesde = sanciones.stream()
                .map(Sancion::getFechaFin)
                .filter(fin -> fin.isAfter(hoy))
                .max(Comparator.naturalOrder())
                .orElse(null);

        return new MisPrestamosResponse(lector.usuCodigo(), lector.nombres() + " " + lector.apellidos(),
                lector.tipo(), activos, ReglasPrestamo.limitePrestamos(lector), pendientes, vencidos,
                habilitadoDesde, itemsPrestamo, itemsReserva, itemsSancion);
    }

    // Mis reservas (lector)
    public List<MisPrestamosResponse.ReservaItem> misReservas(Integer usuCodigo) {
        List<Reserva> reservas = reservaRepository.findByUsuCodigoOrderByFechaReservaDesc(usuCodigo);
        Map<Integer, String> titulos = titulos(reservas.stream().map(Reserva::getLibCodigo).toList());
        return reservas.stream()
                .map(r -> new MisPrestamosResponse.ReservaItem(r.getCodigo(), r.getNumero(), r.getLibCodigo(),
                        titulos.get(r.getLibCodigo()), r.getFechaReserva(), r.getFechaLimite(), r.getEstado().name()))
                .toList();
    }

    // CU-08: préstamos activos vencidos, el de mayor atraso primero
    public List<VencidoResponse> vencidos() {
        LocalDate hoy = LocalDate.now(clock);
        List<Prestamo> prestamos = prestamoRepository
                .findByEstadoAndFechaVencimientoBeforeOrderByFechaVencimientoAsc(EstadoPrestamo.ACTIVO, hoy);
        Map<Integer, String> titulos = titulos(prestamos.stream().map(Prestamo::getLibCodigo).toList());
        Map<Integer, LectorDto> datos = datosLectores(prestamos.stream().map(Prestamo::getUsuCodigo).toList());
        return prestamos.stream()
                .map(p -> {
                    LectorDto l = datos.get(p.getUsuCodigo());
                    return new VencidoResponse(p.getCodigo(), p.getUsuCodigo(),
                            l != null ? l.nombres() + " " + l.apellidos() : null,
                            l != null ? l.correo() : null,
                            p.getLibCodigo(), titulos.get(p.getLibCodigo()), p.getFechaVencimiento(),
                            ChronoUnit.DAYS.between(p.getFechaVencimiento(), hoy));
                })
                .toList();
    }

    // CU-09: libros más prestados en [desde, hasta] (ambos inclusive)
    public List<LibroMasPrestadoResponse> masPrestados(LocalDate desde, LocalDate hasta) {
        if (desde.isAfter(hasta)) {
            throw new DatoInvalidoException("RANGO_FECHAS", "La fecha inicial no puede ser posterior a la final");
        }
        var filas = prestamoRepository.librosMasPrestados(desde.atStartOfDay(), hasta.plusDays(1).atStartOfDay());
        Map<Integer, String> titulos = titulos(filas.stream().map(f -> f.getLibCodigo()).toList());
        return filas.stream()
                .map(f -> new LibroMasPrestadoResponse(f.getLibCodigo(), titulos.get(f.getLibCodigo()), f.getVeces()))
                .toList();
    }

    private boolean esVencido(Prestamo p, LocalDate hoy) {
        return p.getEstado() == EstadoPrestamo.ACTIVO && p.getFechaVencimiento().isBefore(hoy);
    }

    // Consulta degradada: si ms-libros falla, el título queda vacío en lugar de romper la pantalla
    private Map<Integer, String> titulos(Collection<Integer> libCodigos) {
        Map<Integer, String> mapa = new HashMap<>();
        for (Integer id : new HashSet<>(libCodigos)) {
            try {
                mapa.put(id, libroGateway.obtenerPorId(id).titulo());
            } catch (ApiException e) {
                log.warn("No se pudo obtener el título del libro {}: {}", id, e.getMessage());
            }
        }
        return mapa;
    }

    private Map<Integer, LectorDto> datosLectores(Collection<Integer> usuCodigos) {
        Map<Integer, LectorDto> mapa = new HashMap<>();
        for (Integer id : new HashSet<>(usuCodigos)) {
            try {
                mapa.put(id, lectores.obtenerPorId(id));
            } catch (ApiException e) {
                log.warn("No se pudo obtener al usuario {}: {}", id, e.getMessage());
            }
        }
        return mapa;
    }

    // RN08: préstamos activos y reservas pendientes de un lector
    public PendientesResponse pendientes(Integer usuCodigo) {
        return new PendientesResponse(usuCodigo,
                prestamoRepository.countByUsuCodigoAndEstado(usuCodigo, EstadoPrestamo.ACTIVO),
                reservaRepository.countByUsuCodigoAndEstado(usuCodigo, EstadoReserva.PENDIENTE));
    }
}
