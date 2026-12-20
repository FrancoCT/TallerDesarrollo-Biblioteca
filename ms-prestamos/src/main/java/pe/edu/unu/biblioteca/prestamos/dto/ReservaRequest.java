package pe.edu.unu.biblioteca.prestamos.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

// CU-11: el lector reserva por ISBN (su identidad viene del token)
public record ReservaRequest(
        @NotBlank(message = "El ISBN es obligatorio")
        @Pattern(regexp = "\\d{13}", message = "ISBN inválido: debe tener exactamente 13 dígitos")
        String isbn
) { }
