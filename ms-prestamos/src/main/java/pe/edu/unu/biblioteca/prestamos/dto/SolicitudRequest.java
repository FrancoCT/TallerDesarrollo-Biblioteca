package pe.edu.unu.biblioteca.prestamos.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

// El lector solicita un libro por ISBN (su identidad viene del token)
public record SolicitudRequest(
        @NotBlank(message = "El ISBN es obligatorio")
        @Pattern(regexp = "\\d{13}", message = "ISBN inválido: debe tener exactamente 13 dígitos")
        String isbn
) { }
