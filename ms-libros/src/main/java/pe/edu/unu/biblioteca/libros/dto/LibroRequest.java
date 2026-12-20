package pe.edu.unu.biblioteca.libros.dto;

import jakarta.validation.constraints.*;
import pe.edu.unu.biblioteca.libros.validation.IsbnValido;

// CU-04 / RF03: registro y edición de libros (el año máximo lo valida el servicio con el Clock)
public record LibroRequest(
        @NotBlank(message = "El ISBN es obligatorio")
        @IsbnValido
        String isbn,

        @NotBlank(message = "El título es obligatorio")
        @Size(max = 150, message = "El título admite hasta 150 caracteres")
        String titulo,

        @NotBlank(message = "El autor es obligatorio")
        @Size(max = 100, message = "El autor admite hasta 100 caracteres")
        String autor,

        @Size(max = 80, message = "La editorial admite hasta 80 caracteres")
        String editorial,

        @NotNull(message = "El año es obligatorio")
        @Min(value = 1900, message = "El año debe ser 1900 o posterior")
        Integer anio,

        @NotNull(message = "La categoría es obligatoria")
        Integer catCodigo,

        @NotNull(message = "El stock total es obligatorio")
        @Min(value = 1, message = "El stock total debe estar entre 1 y 999")
        @Max(value = 999, message = "El stock total debe estar entre 1 y 999")
        Integer stockTotal,

        @Pattern(regexp = "^[A-Z0-9-]{3,20}$", message = "La ubicación debe tener de 3 a 20 caracteres en mayúsculas, dígitos o guiones (ej. EST-04-B)")
        String ubicacion) { }
