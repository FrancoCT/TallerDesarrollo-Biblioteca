package pe.edu.unu.biblioteca.libros.dto;

import pe.edu.unu.biblioteca.libros.entity.Libro;

// GET /api/libros/{id} y /isbn/{isbn} (ms-prestamos ya no los usa: tiene su copia local)
public record LibroResponse(Integer libCodigo, String isbn, String titulo, String autor, String ubicacion,
                            Integer stockTotal, Integer stockDisponible, Boolean estado) {
    public static LibroResponse de(Libro l) {
        return new LibroResponse(l.getCodigo(), l.getIsbn(), l.getTitulo(), l.getAutor(), l.getUbicacion(),
                l.getStockTotal().intValue(), l.getStockDisponible().intValue(), l.getEstado());
    }
}
