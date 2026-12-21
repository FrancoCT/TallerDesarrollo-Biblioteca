package pe.edu.unu.biblioteca.prestamos.dto;

import pe.edu.unu.biblioteca.prestamos.entity.LibroCopia;
import pe.edu.unu.biblioteca.prestamos.entity.Prestamo;

import java.time.LocalDateTime;

// Lo que ve el lector al solicitar: con este código recoge el libro en el mostrador
public record SolicitudResponse(
        Integer preCodigo,
        String codigoRecojo,
        Integer libCodigo,
        String tituloLibro,
        String ubicacion,
        LocalDateTime fechaSolicitud,
        LocalDateTime fechaLimiteRecojo,
        String estado
) {
    public static SolicitudResponse de(Prestamo p, LibroCopia libro) {
        return new SolicitudResponse(p.getCodigo(), p.getCodigoRecojo(), p.getLibCodigo(), libro.getTitulo(),
                libro.getUbicacion(), p.getFechaSolicitud(), p.getFechaLimiteRecojo(), p.getEstado().name());
    }
}
