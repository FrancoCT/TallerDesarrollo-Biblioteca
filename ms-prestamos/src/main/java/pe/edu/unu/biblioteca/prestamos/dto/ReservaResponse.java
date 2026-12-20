package pe.edu.unu.biblioteca.prestamos.dto;

import pe.edu.unu.biblioteca.prestamos.client.dto.LibroDto;
import pe.edu.unu.biblioteca.prestamos.entity.Reserva;

import java.time.LocalDateTime;

// Lo que ve el lector al reservar (CU-11)
public record ReservaResponse(
        Integer resCodigo,
        String numero,
        Integer libCodigo,
        String tituloLibro,
        String ubicacion,
        LocalDateTime fechaReserva,
        LocalDateTime fechaLimite,
        String estado
) {
    public static ReservaResponse de(Reserva r, LibroDto libro) {
        return new ReservaResponse(r.getCodigo(), r.getNumero(), r.getLibCodigo(), libro.titulo(), libro.ubicacion(),
                r.getFechaReserva(), r.getFechaLimite(), r.getEstado().name());
    }
}
