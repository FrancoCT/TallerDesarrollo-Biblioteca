package pe.edu.unu.biblioteca.usuarios.dto;

// Respuesta del login: el portal guarda el token y, si debeCambiarPassword es true, muestra la pantalla de cambio
public record LoginResponse(
        String token,
        String tipoToken,          // "Bearer"
        long expiraEnSegundos,
        Integer usuCodigo,
        String nombre,
        String rol,
        boolean debeCambiarPassword
) { }
