package pe.edu.unu.biblioteca.libros.dto;

import pe.edu.unu.biblioteca.libros.entity.Libro;

// CU-02 / CU-04: libro con su categoría y "disponibles de total" (ej. "1 de 3")
public record LibroCatalogoResponse(Integer libCodigo, String isbn, String titulo, String autor, String editorial,
                                    Integer anio, Integer catCodigo, String categoria, String ubicacion,
                                    Integer stockTotal, Integer stockDisponible, String disponibles, Boolean estado) {
    // Requiere la categoría cargada (join fetch o dentro de la transacción)
    public static LibroCatalogoResponse de(Libro l) {
        return new LibroCatalogoResponse(l.getCodigo(), l.getIsbn(), l.getTitulo(), l.getAutor(), l.getEditorial(),
                l.getAnio().intValue(), l.getCategoria().getCodigo(), l.getCategoria().getNombre(), l.getUbicacion(),
                l.getStockTotal().intValue(), l.getStockDisponible().intValue(),
                l.getStockDisponible() + " de " + l.getStockTotal(), l.getEstado());
    }
}
