package pe.edu.unu.biblioteca.prestamos.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import pe.edu.unu.biblioteca.prestamos.entity.EstadoPrestamo;
import pe.edu.unu.biblioteca.prestamos.entity.Prestamo;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PrestamoRepository extends JpaRepository<Prestamo, Integer> {

    // RN01: solicitudes + préstamos en curso del lector
    long countByUsuCodigoAndEstadoIn(Integer usuCodigo, Collection<EstadoPrestamo> estados);

    // RN04: ¿tiene algún préstamo ACTIVO con vencimiento anterior a hoy?
    boolean existsByUsuCodigoAndEstadoAndFechaVencimientoBefore(Integer usuCodigo, EstadoPrestamo estado, LocalDate fechaVencimiento);

    // RN06: ¿ya tiene ese libro solicitado o en préstamo?
    boolean existsByUsuCodigoAndLibCodigoAndEstadoIn(Integer usuCodigo, Integer libCodigo, Collection<EstadoPrestamo> estados);

    // RN03: ejemplares en uso de un libro (apartados por una solicitud o prestados)
    long countByLibCodigoAndEstadoIn(Integer libCodigo, Collection<EstadoPrestamo> estados);

    // CU-03: todo lo del lector (más recientes primero)
    List<Prestamo> findByUsuCodigoOrderByFechaSolicitudDesc(Integer usuCodigo);

    // CU-12: el bibliotecario busca la solicitud por su código de recojo
    Optional<Prestamo> findByCodigoRecojo(String codigoRecojo);

    // CU-08: préstamos vencidos (el más atrasado primero)
    List<Prestamo> findByEstadoAndFechaVencimientoBeforeOrderByFechaVencimientoAsc(EstadoPrestamo estado, LocalDate fechaVencimiento);

    // Tarea diaria 8:00 (evento prestamo.por-vencer): vencen en la fecha indicada
    List<Prestamo> findByEstadoAndFechaVencimiento(EstadoPrestamo estado, LocalDate fechaVencimiento);

    // Tarea cada hora (RN09): solicitudes cuyo plazo de recojo pasó
    List<Prestamo> findByEstadoAndFechaLimiteRecojoBefore(EstadoPrestamo estado, LocalDateTime limite);

    // Para generar el siguiente código de recojo R-000123
    @Query(value = "SELECT COALESCE(MAX(CAST(SUBSTRING(PreCodigoRecojo, 3) AS UNSIGNED)), 0) FROM Prestamo",
           nativeQuery = true)
    long ultimoNumeroRecojo();

    // CU-09: libros más prestados (entregados) en un rango [desde, hasta)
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
