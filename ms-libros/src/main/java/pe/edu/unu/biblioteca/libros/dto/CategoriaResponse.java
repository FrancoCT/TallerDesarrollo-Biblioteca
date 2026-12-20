package pe.edu.unu.biblioteca.libros.dto;

import pe.edu.unu.biblioteca.libros.entity.Categoria;

public record CategoriaResponse(Integer catCodigo, String nombre, String descripcion, Boolean estado) {
    public static CategoriaResponse de(Categoria c) {
        return new CategoriaResponse(c.getCodigo(), c.getNombre(), c.getDescripcion(), c.getEstado());
    }
}
