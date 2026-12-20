package pe.edu.unu.biblioteca.prestamos.dto;

import pe.edu.unu.biblioteca.prestamos.client.dto.UsuarioDto;
import pe.edu.unu.biblioteca.prestamos.entity.Prestamo;

import java.time.LocalDate;
import java.time.LocalDateTime;

// Comprobante de préstamo o de devolución
public record PrestamoResponse(
        Integer preCodigo,
        Integer usuCodigo,
        String lector,
        Integer libCodigo,
        String tituloLibro,
        LocalDateTime fechaPrestamo,
        LocalDate fechaVencimiento,
        LocalDateTime fechaDevolucion,
        Integer diasRetraso,
        String estado,
        LocalDate habilitadoDesde   // solo si se generó sanción (RN07)
) {
    public static PrestamoResponse de(Prestamo p, UsuarioDto lector, String titulo, LocalDate habilitadoDesde) {
        return new PrestamoResponse(p.getCodigo(), p.getUsuCodigo(), lector.nombres() + " " + lector.apellidos(),
                p.getLibCodigo(), titulo, p.getFechaPrestamo(), p.getFechaVencimiento(), p.getFechaDevolucion(),
                p.getDiasRetraso().intValue(), p.getEstado().name(), habilitadoDesde);
    }
}
