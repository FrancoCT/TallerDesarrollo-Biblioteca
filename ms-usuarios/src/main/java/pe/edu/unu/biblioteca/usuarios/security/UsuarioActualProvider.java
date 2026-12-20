package pe.edu.unu.biblioteca.usuarios.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import pe.edu.unu.biblioteca.usuarios.exception.AccesoDenegadoException;
import pe.edu.unu.biblioteca.usuarios.exception.NoAutenticadoException;

@Component
public class UsuarioActualProvider {

    public UsuarioActual obtener() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof Jwt jwt)) {
            throw new NoAutenticadoException("Debe iniciar sesión");
        }
        return new UsuarioActual(Integer.valueOf(jwt.getSubject()), jwt.getClaimAsString("rol"));
    }

    // El propio usuario, el bibliotecario o un servicio interno (tareas programadas de ms-prestamos)
    public UsuarioActual requerirPropietarioBibliotecarioOServicio(Integer usuCodigo) {
        UsuarioActual u = obtener();
        if (!u.esBibliotecario() && !u.esServicio() && !u.usuCodigo().equals(usuCodigo)) {
            throw new AccesoDenegadoException("ACCESO_AJENO", "Solo puede consultar sus propios datos");
        }
        return u;
    }

    // Solo el propio usuario (cambio de contraseña)
    public UsuarioActual requerirPropietario(Integer usuCodigo) {
        UsuarioActual u = obtener();
        if (!u.usuCodigo().equals(usuCodigo)) {
            throw new AccesoDenegadoException("ACCESO_AJENO", "Solo puede cambiar su propia contraseña");
        }
        return u;
    }
}
