package pe.edu.unu.biblioteca.prestamos.libro;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.LocalDateTime;

// Evento libro.* que publica ms-libros: trae el estado completo del libro
@JsonIgnoreProperties(ignoreUnknown = true)
public record LibroEventoRecibido(
        String eventoId,
        String tipo,                 // LIBRO_REGISTRADO | LIBRO_ACTUALIZADO | LIBRO_SINCRONIZADO
        LocalDateTime fecha,
        Integer libCodigo,
        String isbn,
        String titulo,
        String autor,
        String ubicacion,
        Integer stockTotal,
        Boolean activo
) {
    public boolean esValido() {
        return libCodigo != null && libCodigo > 0 && fecha != null && isbn != null && isbn.matches("\\d{13}")
                && titulo != null && autor != null && stockTotal != null && stockTotal >= 0 && activo != null;
    }
}
