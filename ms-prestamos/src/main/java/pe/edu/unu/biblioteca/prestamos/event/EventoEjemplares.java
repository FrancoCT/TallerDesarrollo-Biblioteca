package pe.edu.unu.biblioteca.prestamos.event;

import java.time.LocalDateTime;
import java.util.UUID;

// ejemplares.actualizados -> ms-libros: cuántos ejemplares de un libro están en uso (SOLICITADO + ACTIVO).
// Lleva el número ABSOLUTO (no "+1"/"-1"): si un evento se repite o llega tarde, no descuadra el stock;
// ms-libros descarta el que sea más viejo que el último aplicado (por la fecha).
public record EventoEjemplares(
        String eventoId,
        TipoEvento tipo,
        LocalDateTime fecha,
        Integer libCodigo,
        long enUso
) implements EventoDeSalida {

    public static EventoEjemplares de(Integer libCodigo, long enUso, LocalDateTime fecha) {
        return new EventoEjemplares(UUID.randomUUID().toString(), TipoEvento.EJEMPLARES_ACTUALIZADOS, fecha, libCodigo, enUso);
    }
}
