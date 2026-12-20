package pe.edu.unu.biblioteca.usuarios.dto;

import jakarta.validation.constraints.*;
import pe.edu.unu.biblioteca.usuarios.entity.TipoUsuario;

// CU-05: datos del lector (matriz de validaciones, RNF03)
public record UsuarioRequest(
        @NotBlank(message = "El código universitario es obligatorio")
        @Pattern(regexp = "\\d{10}", message = "El código universitario debe tener exactamente 10 dígitos")
        String codigoUniversitario,

        @NotBlank(message = "El DNI es obligatorio")
        @Pattern(regexp = "\\d{8}", message = "El DNI debe tener exactamente 8 dígitos")
        String dni,

        @NotBlank(message = "Los nombres son obligatorios")
        @Pattern(regexp = "^[\\p{L} ]{2,60}$", message = "Los nombres deben tener entre 2 y 60 letras (solo letras y espacios)")
        String nombres,

        @NotBlank(message = "Los apellidos son obligatorios")
        @Pattern(regexp = "^[\\p{L} ]{2,80}$", message = "Los apellidos deben tener entre 2 y 80 letras (solo letras y espacios)")
        String apellidos,

        // @Pattern equivalente al CHECK ck_usu_correo de la BD (exige un punto en el dominio)
        @NotBlank(message = "El correo es obligatorio")
        @Email(message = "El correo no tiene un formato válido")
        @Pattern(regexp = "^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$", message = "El correo debe tener un dominio válido (ej. nombre@gmail.com)")
        @Size(max = 100, message = "El correo no puede superar 100 caracteres")
        String correo,

        @NotNull(message = "El tipo es obligatorio (ALUMNO, DOCENTE o BIBLIOTECARIO)")
        TipoUsuario tipo
) { }
