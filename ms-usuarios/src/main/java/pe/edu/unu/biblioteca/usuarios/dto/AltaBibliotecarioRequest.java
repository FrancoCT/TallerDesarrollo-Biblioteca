package pe.edu.unu.biblioteca.usuarios.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

// Alta de un bibliotecario: solo su código; nombres y correo salen del padrón de personal
public record AltaBibliotecarioRequest(
        @NotBlank(message = "El código es obligatorio")
        @Pattern(regexp = "\\d{10}", message = "El código debe tener exactamente 10 dígitos")
        String codigo
) { }
