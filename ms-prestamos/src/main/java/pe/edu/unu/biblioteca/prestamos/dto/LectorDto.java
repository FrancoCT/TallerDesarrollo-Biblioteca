package pe.edu.unu.biblioteca.prestamos.dto;

// Datos del lector tomados de la copia LOCAL (tabla Lector), no de una llamada a ms-usuarios
public record LectorDto(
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
