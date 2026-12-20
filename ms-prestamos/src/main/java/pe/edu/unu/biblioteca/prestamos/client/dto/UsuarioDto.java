package pe.edu.unu.biblioteca.prestamos.client.dto;

// Respuesta de ms-usuarios: GET /api/usuarios/codigo/{codigo}
public record UsuarioDto(
        Integer usuCodigo,
        String codigoUniversitario,
        String dni,
        String nombres,
        String apellidos,
        String correo,
        String tipo,      // ALUMNO | DOCENTE | BIBLIOTECARIO
        Boolean estado    // true = activo
) {
    public boolean esLector() {
        return "ALUMNO".equals(tipo) || "DOCENTE".equals(tipo);
    }
}
