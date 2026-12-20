package pe.edu.unu.biblioteca.prestamos.security;

// Usuario que hace la petición (por ahora desde cabeceras; en la Fase 8 desde el JWT)
public record UsuarioActual(Integer usuCodigo, String rol) {

    public boolean esBibliotecario() {
        return "BIBLIOTECARIO".equals(rol);
    }

    public boolean esLector() {
        return "ALUMNO".equals(rol) || "DOCENTE".equals(rol);
    }
}
