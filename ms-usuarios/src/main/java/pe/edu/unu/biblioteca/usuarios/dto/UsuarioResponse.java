package pe.edu.unu.biblioteca.usuarios.dto;

import pe.edu.unu.biblioteca.usuarios.entity.Usuario;

// JSON público del usuario: NUNCA incluye contraseña ni datos de bloqueo (RNF05)
public record UsuarioResponse(
        Integer usuCodigo,
        String codigoUniversitario,
        String dni,
        String nombres,
        String apellidos,
        String correo,
        String tipo,
        Boolean estado
) {
    public static UsuarioResponse de(Usuario u) {
        return new UsuarioResponse(u.getCodigo(), u.getCodigoUniversitario(), u.getDni(), u.getNombres(),
                u.getApellidos(), u.getCorreo(), u.getTipo().name(), u.getEstado());
    }
}
