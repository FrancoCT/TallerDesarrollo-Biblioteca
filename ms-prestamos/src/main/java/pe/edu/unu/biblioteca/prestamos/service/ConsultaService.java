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
import pe.edu.unu.biblioteca.prestamos.lector.LectorService;
import pe.edu.unu.biblioteca.prestamos.repository.LibroCopiaRepository;
import pe.edu.unu.biblioteca.prestamos.repository.PrestamoRepository;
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
    private final LectorService lectores;   // copia local: no llama a ms-usuarios
    private final LibroCopiaRepository libros;   // copia local: no llama a ms-libros
    private final Clock clock;

    // CU-03: solicitudes, préstamos, sanciones y resumen del lector (una sola lista)
    public MisPrestamosResponse misPrestamos(Integer usuCodigo) {
        LectorDto lector = lectores.obtenerPorId(usuCodigo);
        LocalDate hoy = LocalDate.now(clock);

        List<Prestamo> prestamos = prestamoRepository.findByUsuCodigoOrderByFechaSolicitudDesc(usuCodigo);
        List<Sancion> sanciones = sancionRepository.findByUsuCodigoOrderByFechaInicioDesc(usuCodigo);
        Map<Integer, String> titulos = titulos(prestamos.stream().map(Prestamo::getLibCodigo).toList());

        List<MisPrestamosResponse.PrestamoItem> items = prestamos.stream()
                .map(p -> new MisPrestamosResponse.PrestamoItem(p.getCodigo(), p.getCodigoRecojo(), p.getLibCodigo(),
                        titulos.get(p.getLibCodigo()), p.getEstado().name(), p.getFechaSolicitud(),
                        p.getFechaLimiteRecojo(), p.getFechaPrestamo(), p.getFechaVencimiento(),
                        p.getFechaDevolucion(), p.getDiasRetraso().intValue(), esVencido(p, hoy)))
                .toList();
        List<MisPrestamosResponse.SancionItem> itemsSancion = sanciones.stream()
                .map(s -> new MisPrestamosResponse.SancionItem(s.getCodigo(),
                        s.getPrestamo() != null ? s.getPrestamo().getCodigo() : null,
                        s.getFechaInicio(), s.getFechaFin(), s.getMotivo(), s.getFechaFin().isAfter(hoy)))
                .toList();

        long activos = contar(prestamos, EstadoPrestamo.ACTIVO);
        long pendientes = contar(prestamos, EstadoPrestamo.SOLICITADO);
        long vencidos = prestamos.stream().filter(p -> esVencido(p, hoy)).count();
        LocalDate habilitadoDesde = sanciones.stream()
                .map(Sancion::getFechaFin)
                .filter(fin -> fin.isAfter(hoy))
                .max(Comparator.naturalOrder())
                .orElse(null);

        return new MisPrestamosResponse(lector.usuCodigo(), lector.nombres() + " " + lector.apellidos(),
                lector.tipo(), activos, pendientes, ReglasPrestamo.limitePrestamos(lector), vencidos,
                habilitadoDesde, items, itemsSancion);
    }

    // Mostrador: busca al lector por su código universitario en la copia local y trae su situación
    public AtencionResponse atencion(String codigoUniversitario) {
        if (codigoUniversitario == null || !codigoUniversitario.matches("\\d{10}")) {
            throw new DatoInvalidoException("CODIGO_UNIVERSITARIO_INVALIDO", "El código universitario debe tener 10 dígitos");
        }
        LectorDto lector = lectores.obtenerPorCodigo(codigoUniversitario);
        return new AtencionResponse(lector, misPrestamos(lector.usuCodigo()));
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
                            l != null ? l.codigoUniversitario() : null,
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

    private long contar(List<Prestamo> prestamos, EstadoPrestamo estado) {
        return prestamos.stream().filter(p -> p.getEstado() == estado).count();
    }

    private boolean esVencido(Prestamo p, LocalDate hoy) {
        return p.getEstado() == EstadoPrestamo.ACTIVO && p.getFechaVencimiento().isBefore(hoy);
    }

    // Títulos desde la copia local: una sola consulta, sin depender de que ms-libros esté encendido
    private Map<Integer, String> titulos(Collection<Integer> libCodigos) {
        Map<Integer, String> mapa = new HashMap<>();
        libros.findAllById(new HashSet<>(libCodigos)).forEach(l -> mapa.put(l.getLibCodigo(), l.getTitulo()));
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
}
