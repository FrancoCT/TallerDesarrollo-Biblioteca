package pe.edu.unu.biblioteca.libros.event;

import pe.edu.unu.biblioteca.libros.entity.Libro;

import java.time.LocalDateTime;
import java.util.UUID;

// libro.* -> ms-prestamos (su copia local LibroCopia). Trae el estado COMPLETO del libro: quien lo recibe
// reemplaza su copia si el evento no es más viejo que ella, así no importa si llega repetido o tarde.
public record LibroEvento(
        String eventoId,
        String tipo,
        LocalDateTime fecha,
        Integer libCodigo,
        String isbn,
        String titulo,
        String autor,
        String ubicacion,
        Integer stockTotal,
        Boolean activo
) {
    public static final String REGISTRADO = "LIBRO_REGISTRADO";
    public static final String ACTUALIZADO = "LIBRO_ACTUALIZADO";
    public static final String SINCRONIZADO = "LIBRO_SINCRONIZADO";   // al arrancar ms-libros

    public static LibroEvento de(Libro l, String tipo, LocalDateTime fecha) {
        return new LibroEvento(UUID.randomUUID().toString(), tipo, fecha, l.getCodigo(), l.getIsbn(), l.getTitulo(),
                l.getAutor(), l.getUbicacion(), l.getStockTotal().intValue(), l.getEstado());
    }

    // LIBRO_REGISTRADO -> libro.registrado
    public String routingKey() {
        return "libro." + tipo.substring("LIBRO_".length()).toLowerCase();
    }
}
