package pe.edu.unu.biblioteca.prestamos.repository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import pe.edu.unu.biblioteca.prestamos.entity.EstadoPrestamo;
import pe.edu.unu.biblioteca.prestamos.entity.EstadoReserva;
import pe.edu.unu.biblioteca.prestamos.entity.Reserva;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class RepositoriosIntegracionTest {

    @Autowired PrestamoRepository prestamoRepository;
    @Autowired SancionRepository sancionRepository;
    @Autowired ReservaRepository reservaRepository;

    @Test
    void cargaLosDatosDePrueba() {
        assertThat(prestamoRepository.count()).isEqualTo(10);
        assertThat(sancionRepository.count()).isEqualTo(1);
        assertThat(reservaRepository.count()).isEqualTo(4);
    }

    @Test
    void rn01_lector4TieneTresPrestamosActivos() {
        long activos = prestamoRepository.countByUsuCodigoAndEstado(4, EstadoPrestamo.ACTIVO);
        long pendientes = reservaRepository.countByUsuCodigoAndEstado(4, EstadoReserva.PENDIENTE);
        assertThat(activos + pendientes).isEqualTo(3);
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
        assertThat(prestamoRepository.existsByUsuCodigoAndLibCodigoAndEstado(2, 1, EstadoPrestamo.ACTIVO)).isTrue();
        assertThat(prestamoRepository.existsByUsuCodigoAndLibCodigoAndEstado(2, 2, EstadoPrestamo.ACTIVO)).isFalse();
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
    void cu12_buscarReservaPorCodigo() {
        Reserva r = reservaRepository.findByNumero("R-000001").orElseThrow();
        assertThat(r.getUsuCodigo()).isEqualTo(2);
        assertThat(r.getFechaLimite()).isEqualTo(r.getFechaReserva().plusHours(48));
    }
}
