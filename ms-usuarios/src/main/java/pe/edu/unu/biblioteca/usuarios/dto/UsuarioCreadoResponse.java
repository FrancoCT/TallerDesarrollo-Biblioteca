package pe.edu.unu.biblioteca.usuarios.dto;

// La contraseña inicial se muestra UNA sola vez para entregarla al lector
public record UsuarioCreadoResponse(UsuarioResponse usuario, String passwordInicial) { }
