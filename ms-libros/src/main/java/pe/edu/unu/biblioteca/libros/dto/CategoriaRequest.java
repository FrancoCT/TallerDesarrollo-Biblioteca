package pe.edu.unu.biblioteca.libros.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// RF04: registro y edición de categorías
public record CategoriaRequest(
        @NotBlank(message = "El nombre es obligatorio")
        @Size(min = 3, max = 50, message = "El nombre debe tener entre 3 y 50 caracteres")
        String nombre,

        @Size(max = 200, message = "La descripción admite hasta 200 caracteres")
        String descripcion) { }
