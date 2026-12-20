package pe.edu.unu.biblioteca.usuarios.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

// Registro por cuenta propia: nombres, apellidos, correo y tipo NO se escriben, se toman del padrón
public record RegistroRequest(
        @NotBlank(message = "El código universitario es obligatorio")
        @Pattern(regexp = "\\d{10}", message = "El código universitario debe tener exactamente 10 dígitos")
        String codigoUniversitario,

        @NotBlank(message = "El DNI es obligatorio")
        @Pattern(regexp = "\\d{8}", message = "El DNI debe tener exactamente 8 dígitos")
        String dni,

        @NotBlank(message = "La contraseña es obligatoria")
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).{8,72}$",
                 message = "La contraseña debe tener entre 8 y 72 caracteres, con al menos una letra y un número")
        String password
) { }
