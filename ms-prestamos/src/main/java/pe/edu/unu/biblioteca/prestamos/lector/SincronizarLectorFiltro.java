package pe.edu.unu.biblioteca.prestamos.lector;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;

// Se ejecuta después de validar el JWT (ver SecurityConfig). Si quien llama es un lector, completa o
// refresca su copia local con los datos del token. Si falla, la petición sigue igual (solo se avisa en el log).
// No es @Component a propósito: así Spring Boot no lo registra una segunda vez fuera de la cadena de seguridad.
@Slf4j
public class SincronizarLectorFiltro extends OncePerRequestFilter {

    private static final Set<String> ROLES_LECTOR = Set.of("ALUMNO", "DOCENTE");

    private final LectorService lectores;

    public SincronizarLectorFiltro(LectorService lectores) {
        this.lectores = lectores;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof Jwt jwt && ROLES_LECTOR.contains(jwt.getClaimAsString("rol"))) {
            try {
                lectores.sincronizarDesdeToken(jwt);
            } catch (RuntimeException e) {
                log.warn("No se pudo sincronizar la copia del lector {} desde su token: {}", jwt.getSubject(), e.getMessage());
            }
        }
        chain.doFilter(request, response);
    }
}
