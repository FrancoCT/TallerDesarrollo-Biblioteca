package pe.edu.unu.biblioteca.prestamos.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import pe.edu.unu.biblioteca.prestamos.exception.AccesoDenegadoException;
import pe.edu.unu.biblioteca.prestamos.exception.NoAutenticadoException;

// Identifica al usuario con el JWT de ms-usuarios (Fase 8): sub = UsuCodigo, claim "rol"
@Component
public class UsuarioActualProvider {

    public UsuarioActual obtener() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof Jwt jwt)) {
            throw new NoAutenticadoException("Debe iniciar sesión");
        }
        return new UsuarioActual(Integer.valueOf(jwt.getSubject()), jwt.getClaimAsString("rol"));
    }

    public UsuarioActual requerirBibliotecario() {
        UsuarioActual u = obtener();
        if (!u.esBibliotecario()) {
            throw new AccesoDenegadoException("SOLO_BIBLIOTECARIO", "Esta operación es solo para el bibliotecario");
        }
        return u;
    }

    public UsuarioActual requerirLector() {
        UsuarioActual u = obtener();
        if (!u.esLector()) {
            throw new AccesoDenegadoException("SOLO_LECTOR", "Esta operación es solo para alumnos y docentes");
        }
        return u;
    }

    // El lector solo puede ver lo suyo; el bibliotecario puede ver a cualquiera
    public UsuarioActual requerirPropietarioOBibliotecario(Integer usuCodigo) {
        UsuarioActual u = obtener();
        if (!u.esBibliotecario() && !u.usuCodigo().equals(usuCodigo)) {
            throw new AccesoDenegadoException("ACCESO_AJENO", "Solo puede consultar sus propios préstamos");
        }
        return u;
    }
}
