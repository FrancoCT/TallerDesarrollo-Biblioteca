package pe.edu.unu.biblioteca.prestamos.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pe.edu.unu.biblioteca.prestamos.dto.AtencionResponse;
import pe.edu.unu.biblioteca.prestamos.dto.LectorDto;
import pe.edu.unu.biblioteca.prestamos.dto.LibroMasPrestadoResponse;
import pe.edu.unu.biblioteca.prestamos.dto.MisPrestamosResponse;
import pe.edu.unu.biblioteca.prestamos.dto.VencidoResponse;
import pe.edu.unu.biblioteca.prestamos.entity.*;
import pe.edu.unu.biblioteca.prestamos.exception.DatoInvalidoException;
import pe.edu.unu.biblioteca.prestamos.lector.LectorService;
import pe.edu.unu.biblioteca.prestamos.repository.LibroCopiaRepository;
import pe.edu.unu.biblioteca.prestamos.repository.LibroMasPrestado;
import pe.edu.unu.biblioteca.prestamos.repository.PrestamoRepository;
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
    @Mock LectorService lectores;
    @Mock LibroCopiaRepository libroRepository;

    ConsultaService service;

    final LectorDto alumno = new LectorDto(2, "2021000002", "70000002", "Ana", "Ríos", "ana@gmail.com", "ALUMNO", true);
    final LibroCopia libro1 = new LibroCopia();

    {
        libro1.setLibCodigo(1);
        libro1.setTitulo("Ingeniería del software");
    }

    @BeforeEach
    void setUp() {
        service = new ConsultaService(prestamoRepository, sancionRepository,
                lectores, libroRepository, clock);
    }

    private Prestamo prestamo(int codigo, int usuCodigo, LocalDate vencimiento, EstadoPrestamo estado) {
        Prestamo p = new Prestamo();
        p.setCodigo(codigo);
        p.setUsuCodigo(usuCodigo);
        p.setLibCodigo(1);
        p.setUsuCodigoBibliotecario(1);
        p.setFechaSolicitud(vencimiento.minusDays(8).atTime(9, 0));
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
        Prestamo solicitado = new Prestamo();
        solicitado.setCodigo(11);
        solicitado.setCodigoRecojo("R-000007");
        solicitado.setUsuCodigo(2);
        solicitado.setLibCodigo(1);
        solicitado.setFechaSolicitud(HOY.atTime(8, 0));
        solicitado.setFechaLimiteRecojo(HOY.plusDays(2).atTime(8, 0));
        solicitado.setEstado(EstadoPrestamo.SOLICITADO);
        Sancion s = new Sancion();
        s.setCodigo(1);
        s.setPrestamo(devuelto);
        s.setFechaInicio(HOY.minusDays(1));
        s.setFechaFin(HOY.plusDays(2));
        s.setMotivo("Retraso");
        when(lectores.obtenerPorId(2)).thenReturn(alumno);
        when(prestamoRepository.findByUsuCodigoOrderByFechaSolicitudDesc(2)).thenReturn(List.of(solicitado, activo, devuelto));
        when(sancionRepository.findByUsuCodigoOrderByFechaInicioDesc(2)).thenReturn(List.of(s));
        when(libroRepository.findAllById(any())).thenReturn(List.of(libro1));

        MisPrestamosResponse r = service.misPrestamos(2);

        assertThat(r.prestamosActivos()).isEqualTo(1);
        assertThat(r.limite()).isEqualTo(3);
        assertThat(r.prestamosVencidos()).isZero();
        assertThat(r.habilitadoDesde()).isEqualTo(HOY.plusDays(2));
        assertThat(r.solicitudesPendientes()).isEqualTo(1);
        assertThat(r.prestamos()).hasSize(3);
        assertThat(r.prestamos().get(0).codigoRecojo()).isEqualTo("R-000007");
        assertThat(r.prestamos().get(0).vencido()).isFalse();   // una solicitud no tiene vencimiento
        assertThat(r.prestamos().get(1).titulo()).isEqualTo("Ingeniería del software");
        assertThat(r.sanciones().get(0).vigente()).isTrue();
        assertThat(r.sanciones().get(0).preCodigo()).isEqualTo(9);
    }

    @Test
    void unLibroQueNoEstaEnLaCopiaSeMuestraSinTitulo() {
        when(lectores.obtenerPorId(2)).thenReturn(alumno);
        when(prestamoRepository.findByUsuCodigoOrderByFechaSolicitudDesc(2))
                .thenReturn(List.of(prestamo(10, 2, HOY.minusDays(1), EstadoPrestamo.ACTIVO)));
        when(sancionRepository.findByUsuCodigoOrderByFechaInicioDesc(2)).thenReturn(List.of());
        when(libroRepository.findAllById(any())).thenReturn(List.of());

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
        when(libroRepository.findAllById(any())).thenReturn(List.of(libro1));
        when(lectores.obtenerPorId(2)).thenReturn(alumno);

        List<VencidoResponse> r = service.vencidos();

        assertThat(r).extracting(VencidoResponse::diasAtraso).containsExactly(5L, 1L);
        assertThat(r.get(0).correo()).isEqualTo("ana@gmail.com");
        assertThat(r.get(0).codigoUniversitario()).isEqualTo("2021000002");
    }

    @Test
    void mostrador_buscaAlLectorEnLaCopiaLocalYTraeSuSituacion() {
        when(lectores.obtenerPorCodigo("2021000002")).thenReturn(alumno);
        when(lectores.obtenerPorId(2)).thenReturn(alumno);
        when(prestamoRepository.findByUsuCodigoOrderByFechaSolicitudDesc(2)).thenReturn(List.of());
        when(sancionRepository.findByUsuCodigoOrderByFechaInicioDesc(2)).thenReturn(List.of());
        when(libroRepository.findAllById(any())).thenReturn(List.of());

        AtencionResponse r = service.atencion("2021000002");

        assertThat(r.lector()).isEqualTo(alumno);
        assertThat(r.situacion().usuCodigo()).isEqualTo(2);
        assertThat(r.situacion().limite()).isEqualTo(3);
    }

    @Test
    void mostrador_codigoMalFormadoDevuelve400() {
        for (String codigo : new String[] {"123", "20210000AB", null}) {
            assertThatThrownBy(() -> service.atencion(codigo))
                    .isInstanceOf(DatoInvalidoException.class)
                    .extracting("codigo").isEqualTo("CODIGO_UNIVERSITARIO_INVALIDO");
        }
        verifyNoInteractions(lectores);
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
        when(libroRepository.findAllById(any())).thenReturn(List.of(libro1));

        List<LibroMasPrestadoResponse> r = service.masPrestados(HOY.minusDays(30), HOY);

        assertThat(r).containsExactly(new LibroMasPrestadoResponse(1, "Ingeniería del software", 4L));
    }

}
