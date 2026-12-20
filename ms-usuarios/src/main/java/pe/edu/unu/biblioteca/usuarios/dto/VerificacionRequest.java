package pe.edu.unu.biblioteca.usuarios.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record VerificacionRequest(
        @NotBlank(message = "El código universitario es obligatorio")
        @Pattern(regexp = "\\d{10}", message = "El código universitario debe tener exactamente 10 dígitos")
        String codigoUniversitario,

        @NotBlank(message = "El código de verificación es obligatorio")
        @Pattern(regexp = "\\d{6}", message = "El código de verificación tiene 6 dígitos")
        String codigo
) { }
