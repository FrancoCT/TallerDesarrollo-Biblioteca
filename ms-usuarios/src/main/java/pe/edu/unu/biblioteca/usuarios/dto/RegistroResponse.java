package pe.edu.unu.biblioteca.usuarios.dto;

// Se envió un código al correo institucional (se muestra enmascarado: lu***@unu.edu.pe)
public record RegistroResponse(
        String codigoUniversitario,
        String correo,
        int minutosVigencia
) { }
