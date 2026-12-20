package pe.edu.unu.biblioteca.libros.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

// Cuerpo de PATCH /api/libros/{id}/stock (contrato con ms-prestamos)
public record StockRequest(
        @NotBlank(message = "La operación es obligatoria")
        @Pattern(regexp = "DESCONTAR|REPONER", message = "La operación debe ser DESCONTAR o REPONER")
        String operacion) { }
