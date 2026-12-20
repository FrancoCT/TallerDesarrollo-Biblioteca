package pe.edu.unu.biblioteca.prestamos.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import pe.edu.unu.biblioteca.prestamos.entity.Sancion;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface SancionRepository extends JpaRepository<Sancion, Integer> {

    // RN05: sanción vigente = SanFechaFin posterior a hoy (se decide por fecha, no por SanEstado)
    Optional<Sancion> findFirstByUsuCodigoAndFechaFinAfterOrderByFechaFinDesc(Integer usuCodigo, LocalDate fecha);

    // CU-03: sanciones del lector
    List<Sancion> findByUsuCodigoOrderByFechaInicioDesc(Integer usuCodigo);

    // Tarea diaria: cierra las sanciones cuya fecha fin ya llegó (orden de datos; RN05 sigue por fecha)
    @Modifying
    @Query("update Sancion s set s.estado = pe.edu.unu.biblioteca.prestamos.entity.EstadoSancion.CUMPLIDA "
            + "where s.estado = pe.edu.unu.biblioteca.prestamos.entity.EstadoSancion.VIGENTE and s.fechaFin <= :hoy")
    int marcarCumplidas(@Param("hoy") LocalDate hoy);
}
