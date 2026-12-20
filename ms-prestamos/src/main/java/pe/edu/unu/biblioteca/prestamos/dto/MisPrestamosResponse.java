package pe.edu.unu.biblioteca.prestamos.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

// CU-03: situación completa del lector
public record MisPrestamosResponse(
        Integer usuCodigo,
        String lector,
        String tipo,
        long prestamosActivos,
        int limite,
        long reservasPendientes,
        long prestamosVencidos,
        LocalDate habilitadoDesde,          // null si no tiene sanción vigente
        List<PrestamoItem> prestamos,
        List<ReservaItem> reservas,
        List<SancionItem> sanciones
) {
    public record PrestamoItem(Integer preCodigo, Integer libCodigo, String titulo, LocalDateTime fechaPrestamo,
                               LocalDate fechaVencimiento, LocalDateTime fechaDevolucion, Integer diasRetraso,
                               String estado, boolean vencido) { }

    public record ReservaItem(Integer resCodigo, String numero, Integer libCodigo, String titulo,
                              LocalDateTime fechaReserva, LocalDateTime fechaLimite, String estado) { }

    public record SancionItem(Integer sanCodigo, Integer preCodigo, LocalDate fechaInicio, LocalDate fechaFin,
                              String motivo, boolean vigente) { }
}
