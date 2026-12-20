package pe.edu.unu.biblioteca.prestamos.client.dto;

// Respuesta de ms-libros: GET /api/libros/isbn/{isbn}
public record LibroDto(
        Integer libCodigo,
        String isbn,
        String titulo,
        String autor,
        String ubicacion,
        Integer stockTotal,
        Integer stockDisponible,
        Boolean estado    // true = activo
) { }
