package pe.edu.unu.biblioteca.prestamos.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import pe.edu.unu.biblioteca.prestamos.entity.EstadoPrestamo;
import pe.edu.unu.biblioteca.prestamos.entity.Prestamo;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public interface PrestamoRepository extends JpaRepository<Prestamo, Integer> {

    // RN01: cantidad de préstamos ACTIVOS del lector
    long countByUsuCodigoAndEstado(Integer usuCodigo, EstadoPrestamo estado);

    // RN04: ¿tiene algún préstamo ACTIVO con vencimiento anterior a hoy?
    boolean existsByUsuCodigoAndEstadoAndFechaVencimientoBefore(Integer usuCodigo, EstadoPrestamo estado, LocalDate fechaVencimiento);

    // RN06: ¿ya tiene ese libro en préstamo ACTIVO?
    boolean existsByUsuCodigoAndLibCodigoAndEstado(Integer usuCodigo, Integer libCodigo, EstadoPrestamo estado);

    // CU-03: Mis préstamos (más recientes primero)
    List<Prestamo> findByUsuCodigoOrderByFechaPrestamoDesc(Integer usuCodigo);

    // CU-08: préstamos vencidos (el más atrasado primero)
    List<Prestamo> findByEstadoAndFechaVencimientoBeforeOrderByFechaVencimientoAsc(EstadoPrestamo estado, LocalDate fechaVencimiento);

    // Tarea diaria 8:00 (evento prestamo.por-vencer): vencen en la fecha indicada
    List<Prestamo> findByEstadoAndFechaVencimiento(EstadoPrestamo estado, LocalDate fechaVencimiento);

    // CU-09: libros más prestados en un rango [desde, hasta)
    @Query("""
        select p.libCodigo as libCodigo, count(p) as veces
        from Prestamo p
        where p.fechaPrestamo >= :desde and p.fechaPrestamo < :hasta
        group by p.libCodigo
        order by count(p) desc
    """)
    List<LibroMasPrestado> librosMasPrestados(@Param("desde") LocalDateTime desde,
                                             @Param("hasta") LocalDateTime hasta);
}
