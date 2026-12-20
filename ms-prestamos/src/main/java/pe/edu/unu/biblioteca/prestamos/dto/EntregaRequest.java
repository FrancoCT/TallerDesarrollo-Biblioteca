package pe.edu.unu.biblioteca.prestamos.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

// CU-12: documento presentado en mostrador: DNI (8 dígitos) o carné universitario (10 dígitos)
public record EntregaRequest(
        @NotBlank(message = "El documento es obligatorio")
        @Pattern(regexp = "\\d{8}|\\d{10}", message = "Ingrese el DNI (8 dígitos) o el código universitario (10 dígitos)")
        String documento
) { }
