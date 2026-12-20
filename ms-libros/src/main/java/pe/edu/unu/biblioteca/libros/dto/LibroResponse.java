package pe.edu.unu.biblioteca.libros.dto;

import pe.edu.unu.biblioteca.libros.entity.Libro;

// Contrato con ms-prestamos (LibroDto): los nombres de los campos no se cambian
public record LibroResponse(Integer libCodigo, String isbn, String titulo, String autor, String ubicacion,
                            Integer stockTotal, Integer stockDisponible, Boolean estado) {
    public static LibroResponse de(Libro l) {
        return new LibroResponse(l.getCodigo(), l.getIsbn(), l.getTitulo(), l.getAutor(), l.getUbicacion(),
                l.getStockTotal().intValue(), l.getStockDisponible().intValue(), l.getEstado());
    }
}
