package pe.edu.unu.biblioteca.prestamos.lector;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.LocalDateTime;

// Evento usuario.* que publica ms-usuarios (UsuarioEvento): trae el estado completo del usuario
@JsonIgnoreProperties(ignoreUnknown = true)
public record UsuarioEventoRecibido(
        String eventoId,
        String tipo,                 // USUARIO_REGISTRADO | USUARIO_ACTUALIZADO | USUARIO_DESACTIVADO
        LocalDateTime fecha,
        Integer usuCodigo,
        String codigoUniversitario,
        String dni,
        String nombres,
        String apellidos,
        String correo,
        String tipoUsuario,
        Boolean activo
) {
    public boolean esValido() {
        return usuCodigo != null && usuCodigo > 0 && fecha != null && codigoUniversitario != null
                && nombres != null && apellidos != null && correo != null && tipoUsuario != null && activo != null;
    }
}
