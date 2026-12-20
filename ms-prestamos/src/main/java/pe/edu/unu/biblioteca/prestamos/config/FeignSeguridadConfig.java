package pe.edu.unu.biblioteca.prestamos.config;

import feign.RequestInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import pe.edu.unu.biblioteca.prestamos.security.TokenServicio;

@Configuration
public class FeignSeguridadConfig {

    // Nombre del @FeignClient de ms-libros: solo el rol SERVICIO puede modificar su stock.
    static final String CLIENTE_LIBROS = "ms-libros";

    // ms-libros: siempre token de servicio (el catálogo no depende del usuario).
    // Resto (ms-usuarios): con usuario en sesión reenvía su JWT; sin usuario (tareas programadas), token de servicio.
    @Bean
    public RequestInterceptor propagarToken(TokenServicio tokenServicio) {
        return template -> {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            boolean haciaLibros = template.feignTarget() != null
                    && CLIENTE_LIBROS.equals(template.feignTarget().name());
            String token = (!haciaLibros && auth instanceof JwtAuthenticationToken jwtAuth)
                    ? jwtAuth.getToken().getTokenValue()
                    : tokenServicio.obtener();
            template.header("Authorization", "Bearer " + token);
        };
    }
}
