package pe.edu.unu.biblioteca.libros.dto;

import jakarta.validation.constraints.NotNull;

// Activar (true) o dar de baja / desactivar (false) un libro o una categoría
public record EstadoRequest(
        @NotNull(message = "Indique si queda activo (true) o inactivo (false)")
        Boolean activo) { }
