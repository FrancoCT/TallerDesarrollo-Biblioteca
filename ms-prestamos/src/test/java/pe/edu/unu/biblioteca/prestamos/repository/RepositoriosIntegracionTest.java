package pe.edu.unu.biblioteca.prestamos.repository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import pe.edu.unu.biblioteca.prestamos.entity.EstadoPrestamo;
import pe.edu.unu.biblioteca.prestamos.entity.Prestamo;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class RepositoriosIntegracionTest {

    @Autowired PrestamoRepository prestamoRepository;
    @Autowired SancionRepository sancionRepository;
    @Autowired LibroCopiaRepository libroCopiaRepository;

    @Test
    void cargaLosDatosDePrueba() {
        // 10 préstamos + 3 reservas no entregadas que V4 convirtió en filas de Prestamo
        assertThat(prestamoRepository.count()).isEqualTo(13);
        assertThat(sancionRepository.count()).isEqualTo(1);
    }

    @Test
    void rn01_lector4TieneTresPrestamosActivos() {
        assertThat(prestamoRepository.countByUsuCodigoAndEstadoIn(4, EstadoPrestamo.EN_CURSO)).isEqualTo(3);
    }

    @Test
    void rn04_lector5TienePrestamoVencido() {
        assertThat(prestamoRepository.existsByUsuCodigoAndEstadoAndFechaVencimientoBefore(
                5, EstadoPrestamo.ACTIVO, LocalDate.now())).isTrue();
        // Lector 3 (docente) solo tiene un préstamo DEVUELTO: nunca tendrá vencidos, sin importar la fecha.
        assertThat(prestamoRepository.existsByUsuCodigoAndEstadoAndFechaVencimientoBefore(
                3, EstadoPrestamo.ACTIVO, LocalDate.now())).isFalse();
    }

    @Test
    void rn06_lector2YaTieneElLibro1() {
        assertThat(prestamoRepository.existsByUsuCodigoAndLibCodigoAndEstadoIn(2, 1, EstadoPrestamo.EN_CURSO)).isTrue();
        assertThat(prestamoRepository.existsByUsuCodigoAndLibCodigoAndEstadoIn(2, 2, EstadoPrestamo.EN_CURSO)).isFalse();
    }

    @Test
    void cu08_hayAlMenosUnPrestamoVencido() {
        assertThat(prestamoRepository
                .findByEstadoAndFechaVencimientoBeforeOrderByFechaVencimientoAsc(EstadoPrestamo.ACTIVO, LocalDate.now()))
                .isNotEmpty();
    }

    @Test
    void cu09_reporteDeLibrosMasPrestados() {
        // Rango fijo amplio: no depende del día en que se cargaron los datos de prueba.
        List<LibroMasPrestado> reporte = prestamoRepository.librosMasPrestados(
                LocalDateTime.of(2000, 1, 1, 0, 0), LocalDate.now().plusDays(1).atStartOfDay());
        assertThat(reporte).isNotEmpty();
        assertThat(reporte.get(0).getVeces()).isGreaterThanOrEqualTo(1L);
    }

    @Test
    void cu12_laReservaAntiguaAhoraEsUnaSolicitudConSuCodigo() {
        Prestamo p = prestamoRepository.findByCodigoRecojo("R-000001").orElseThrow();
        assertThat(p.getUsuCodigo()).isEqualTo(2);
        assertThat(p.getEstado()).isEqualTo(EstadoPrestamo.SOLICITADO);
        assertThat(p.getFechaLimiteRecojo()).isEqualTo(p.getFechaSolicitud().plusHours(48));
        assertThat(p.getUsuCodigoBibliotecario()).isNull();
    }

    @Test
    void laReservaEntregadaQuedoUnidaASuPrestamo() {
        Prestamo p = prestamoRepository.findByCodigoRecojo("R-000003").orElseThrow();
        assertThat(p.getEstado()).isNotIn(EstadoPrestamo.SOLICITADO, EstadoPrestamo.CANCELADO, EstadoPrestamo.EXPIRADO);
        assertThat(p.getFechaPrestamo()).isNotNull();
    }

    @Test
    void elSiguienteCodigoDeRecojoContinuaLaNumeracion() {
        assertThat(prestamoRepository.ultimoNumeroRecojo()).isGreaterThanOrEqualTo(4L);
    }

    @Test
    void copiaLocalDeLosLibrosDePrueba() {
        assertThat(libroCopiaRepository.findByIsbn("9780134685991").orElseThrow().getLibCodigo()).isEqualTo(4);
        assertThat(libroCopiaRepository.findById(7).orElseThrow().getActivo()).isFalse();   // dado de baja
    }

    @Test
    void rn03_ejemplaresEnUsoDeUnLibro() {
        // Libro 1: préstamos activos de Ana (1) y de Carlos (2)
        assertThat(prestamoRepository.countByLibCodigoAndEstadoIn(1, EstadoPrestamo.EN_CURSO)).isEqualTo(2);
    }
}
