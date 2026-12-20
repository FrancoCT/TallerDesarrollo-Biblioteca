package pe.edu.unu.biblioteca.usuarios.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

// Matriz de validaciones: mínimo 8 caracteres con al menos una letra y un número
public record CambioPasswordRequest(
        @NotBlank(message = "La contraseña actual es obligatoria")
        String passwordActual,

        @NotBlank(message = "La nueva contraseña es obligatoria")
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).{8,72}$",
                 message = "La contraseña debe tener entre 8 y 72 caracteres, con al menos una letra y un número")
        String passwordNueva
) { }
