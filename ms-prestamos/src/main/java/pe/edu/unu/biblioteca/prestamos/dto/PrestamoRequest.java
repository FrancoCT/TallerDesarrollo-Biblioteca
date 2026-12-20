package pe.edu.unu.biblioteca.prestamos.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

// CU-06: el bibliotecario ingresa código del lector e ISBN (RNF03)
public record PrestamoRequest(
        @NotBlank(message = "El código universitario es obligatorio")
        @Pattern(regexp = "\\d{10}", message = "El código universitario debe tener exactamente 10 dígitos")
        String codigoUniversitario,

        @NotBlank(message = "El ISBN es obligatorio")
        @Pattern(regexp = "\\d{13}", message = "ISBN inválido: debe tener exactamente 13 dígitos")
        String isbn
) { }
