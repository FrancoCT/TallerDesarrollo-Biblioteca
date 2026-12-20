package pe.edu.unu.biblioteca.usuarios.security;

// Usuario autenticado (leído del JWT). Misma forma que en ms-prestamos.
public record UsuarioActual(Integer usuCodigo, String rol) {

    public boolean esBibliotecario() { return "BIBLIOTECARIO".equals(rol); }

    public boolean esServicio() { return "SERVICIO".equals(rol); }
}
