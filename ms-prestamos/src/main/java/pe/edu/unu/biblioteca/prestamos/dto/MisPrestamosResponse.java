package pe.edu.unu.biblioteca.prestamos.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

// CU-03: situación completa del lector. Una sola lista: solicitudes y préstamos son el mismo flujo.
public record MisPrestamosResponse(
        Integer usuCodigo,
        String lector,
        String tipo,
        long prestamosActivos,
        long solicitudesPendientes,
        int limite,                         // RN01: activos + solicitudes pendientes < limite
        long prestamosVencidos,
        LocalDate habilitadoDesde,          // null si no tiene sanción vigente
        List<PrestamoItem> prestamos,
        List<SancionItem> sanciones
) {
    public record PrestamoItem(Integer preCodigo, String codigoRecojo, Integer libCodigo, String titulo,
                               String estado, LocalDateTime fechaSolicitud, LocalDateTime fechaLimiteRecojo,
                               LocalDateTime fechaPrestamo, LocalDate fechaVencimiento,
                               LocalDateTime fechaDevolucion, Integer diasRetraso, boolean vencido) { }

    public record SancionItem(Integer sanCodigo, Integer preCodigo, LocalDate fechaInicio, LocalDate fechaFin,
                              String motivo, boolean vigente) { }
}
