package pe.edu.unu.biblioteca.prestamos.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pe.edu.unu.biblioteca.prestamos.client.dto.LibroDto;
import pe.edu.unu.biblioteca.prestamos.client.dto.UsuarioDto;
import pe.edu.unu.biblioteca.prestamos.dto.LibroMasPrestadoResponse;
import pe.edu.unu.biblioteca.prestamos.dto.MisPrestamosResponse;
import pe.edu.unu.biblioteca.prestamos.dto.PendientesResponse;
import pe.edu.unu.biblioteca.prestamos.dto.VencidoResponse;
import pe.edu.unu.biblioteca.prestamos.entity.*;
import pe.edu.unu.biblioteca.prestamos.exception.DatoInvalidoException;
import pe.edu.unu.biblioteca.prestamos.exception.ServicioNoDisponibleException;
import pe.edu.unu.biblioteca.prestamos.gateway.LibroGateway;
import pe.edu.unu.biblioteca.prestamos.gateway.UsuarioGateway;
import pe.edu.unu.biblioteca.prestamos.repository.LibroMasPrestado;
import pe.edu.unu.biblioteca.prestamos.repository.PrestamoRepository;
import pe.edu.unu.biblioteca.prestamos.repository.ReservaRepository;
import pe.edu.unu.biblioteca.prestamos.repository.SancionRepository;

import java.time.*;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ConsultaServiceTest {

    static final ZoneId LIMA = ZoneId.of("America/Lima");
    static final LocalDate HOY = LocalDate.of(2026, 10, 10);
    final Clock clock = Clock.fixed(HOY.atTime(10, 0).atZone(LIMA).toInstant(), LIMA);

    @Mock PrestamoRepository prestamoRepository;
    @Mock SancionRepository sancionRepository;
    @Mock ReservaRepository reservaRepository;
    @Mock UsuarioGateway usuarioGateway;
    @Mock LibroGateway libroGateway;

    ConsultaService service;

    final UsuarioDto alumno = new UsuarioDto(2, "2021000002", "70000002", "Ana", "Ríos", "ana@gmail.com", "ALUMNO", true);
    final LibroDto libro1 = new LibroDto(1, "9786071503145", "Ingeniería del software", "Pressman", "EST-01-A", 3, 1, true);

    @BeforeEach
    void setUp() {
        service = new ConsultaService(prestamoRepository, sancionRepository, reservaRepository,
                usuarioGateway, libroGateway, clock);
    }

    private Prestamo prestamo(int codigo, int usuCodigo, LocalDate vencimiento, EstadoPrestamo estado) {
        Prestamo p = new Prestamo();
        p.setCodigo(codigo);
        p.setUsuCodigo(usuCodigo);
        p.setLibCodigo(1);
        p.setUsuCodigoBibliotecario(1);
        p.setFechaPrestamo(vencimiento.minusDays(7).atTime(9, 0));
        p.setFechaVencimiento(vencimiento);
        p.setDiasRetraso((short) 0);
        p.setEstado(estado);
        return p;
    }

    @Test
    void cu03_resumenDelLector() {
        Prestamo activo = prestamo(10, 2, HOY.plusDays(3), EstadoPrestamo.ACTIVO);
        Prestamo devuelto = prestamo(9, 2, HOY.minusDays(20), EstadoPrestamo.DEVUELTO);
        Sancion s = new Sancion();
        s.setCodigo(1);
        s.setPrestamo(devuelto);
        s.setFechaInicio(HOY.minusDays(1));
        s.setFechaFin(HOY.plusDays(2));
        s.setMotivo("Retraso");
        when(usuarioGateway.obtenerPorId(2)).thenReturn(alumno);
        when(prestamoRepository.findByUsuCodigoOrderByFechaPrestamoDesc(2)).thenReturn(List.of(activo, devuelto));
        when(reservaRepository.findByUsuCodigoOrderByFechaReservaDesc(2)).thenReturn(List.of());
        when(sancionRepository.findByUsuCodigoOrderByFechaInicioDesc(2)).thenReturn(List.of(s));
        when(libroGateway.obtenerPorId(1)).thenReturn(libro1);

        MisPrestamosResponse r = service.misPrestamos(2);

        assertThat(r.prestamosActivos()).isEqualTo(1);
        assertThat(r.limite()).isEqualTo(3);
        assertThat(r.prestamosVencidos()).isZero();
        assertThat(r.habilitadoDesde()).isEqualTo(HOY.plusDays(2));
        assertThat(r.prestamos()).hasSize(2);
        assertThat(r.prestamos().get(0).titulo()).isEqualTo("Ingeniería del software");
        assertThat(r.sanciones().get(0).vigente()).isTrue();
        assertThat(r.sanciones().get(0).preCodigo()).isEqualTo(9);
    }

    @Test
    void siMsLibrosNoRespondeLaConsultaSeMuestraSinTitulo() {
        when(usuarioGateway.obtenerPorId(2)).thenReturn(alumno);
        when(prestamoRepository.findByUsuCodigoOrderByFechaPrestamoDesc(2))
                .thenReturn(List.of(prestamo(10, 2, HOY.minusDays(1), EstadoPrestamo.ACTIVO)));
        when(reservaRepository.findByUsuCodigoOrderByFechaReservaDesc(2)).thenReturn(List.of());
        when(sancionRepository.findByUsuCodigoOrderByFechaInicioDesc(2)).thenReturn(List.of());
        when(libroGateway.obtenerPorId(1)).thenThrow(new ServicioNoDisponibleException("caído"));

        MisPrestamosResponse r = service.misPrestamos(2);

        assertThat(r.prestamos().get(0).titulo()).isNull();
        assertThat(r.prestamos().get(0).vencido()).isTrue();
        assertThat(r.prestamosVencidos()).isEqualTo(1);
    }

    @Test
    void cu08_vencidosConDiasDeAtraso() {
        when(prestamoRepository.findByEstadoAndFechaVencimientoBeforeOrderByFechaVencimientoAsc(EstadoPrestamo.ACTIVO, HOY))
                .thenReturn(List.of(prestamo(5, 2, HOY.minusDays(5), EstadoPrestamo.ACTIVO),
                        prestamo(6, 2, HOY.minusDays(1), EstadoPrestamo.ACTIVO)));
        when(libroGateway.obtenerPorId(1)).thenReturn(libro1);
        when(usuarioGateway.obtenerPorId(2)).thenReturn(alumno);

        List<VencidoResponse> r = service.vencidos();

        assertThat(r).extracting(VencidoResponse::diasAtraso).containsExactly(5L, 1L);
        assertThat(r.get(0).correo()).isEqualTo("ana@gmail.com");
    }

    @Test
    void cu09_rangoDeFechasInvertido() {
        assertThatThrownBy(() -> service.masPrestados(HOY, HOY.minusDays(1)))
                .isInstanceOf(DatoInvalidoException.class)
                .extracting("codigo").isEqualTo("RANGO_FECHAS");
        verify(prestamoRepository, never()).librosMasPrestados(any(), any());
    }

    @Test
    void cu09_reporteIncluyeElDiaFinal() {
        LibroMasPrestado fila = mock(LibroMasPrestado.class);
        when(fila.getLibCodigo()).thenReturn(1);
        when(fila.getVeces()).thenReturn(4L);
        when(prestamoRepository.librosMasPrestados(HOY.minusDays(30).atStartOfDay(), HOY.plusDays(1).atStartOfDay()))
                .thenReturn(List.of(fila));
        when(libroGateway.obtenerPorId(1)).thenReturn(libro1);

        List<LibroMasPrestadoResponse> r = service.masPrestados(HOY.minusDays(30), HOY);

        assertThat(r).containsExactly(new LibroMasPrestadoResponse(1, "Ingeniería del software", 4L));
    }

    @Test
    void pendientesCuentaPrestamosActivosYReservasPendientes() {   // RN08
        when(prestamoRepository.countByUsuCodigoAndEstado(2, EstadoPrestamo.ACTIVO)).thenReturn(2L);
        when(reservaRepository.countByUsuCodigoAndEstado(2, EstadoReserva.PENDIENTE)).thenReturn(1L);

        PendientesResponse r = service.pendientes(2);

        assertThat(r).isEqualTo(new PendientesResponse(2, 2, 1));
        assertThat(r.tienePendientes()).isTrue();
    }
}
