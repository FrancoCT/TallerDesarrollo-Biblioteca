package pe.edu.unu.biblioteca.prestamos.support;

import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.List;

// Simula en las pruebas al usuario autenticado con un JWT (como lo deja Spring Security)
public final class ContextoSeguridad {

    private ContextoSeguridad() {
    }

    public static void autenticar(int usuCodigo, String rol) {
        Jwt jwt = Jwt.withTokenValue("t")
                .header("alg", "HS256")
                .subject(String.valueOf(usuCodigo))
                .claim("rol", rol)
                .build();
        SecurityContextHolder.getContext().setAuthentication(
                new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_" + rol))));
    }

    public static void limpiar() {
        SecurityContextHolder.clearContext();
    }
}
