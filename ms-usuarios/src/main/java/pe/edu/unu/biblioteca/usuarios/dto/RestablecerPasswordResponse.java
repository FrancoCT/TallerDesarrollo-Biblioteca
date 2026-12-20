package pe.edu.unu.biblioteca.usuarios.dto;

// P4: la contraseña temporal se muestra UNA sola vez para entregarla al usuario (nunca se registra en los logs).
// cuentaDesbloqueada: true si la cuenta estaba bloqueada por intentos fallidos y quedó desbloqueada.
public record RestablecerPasswordResponse(Integer usuCodigo, String passwordTemporal, boolean cuentaDesbloqueada) { }
