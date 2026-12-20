package pe.edu.unu.biblioteca.usuarios.config;

import feign.RequestInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

// Las llamadas Feign a otros microservicios viajan con el JWT del usuario que hizo la petición (RNF05)
@Configuration
public class FeignConfig {

    // Reenvía "Authorization: Bearer <token>"; ms-prestamos valida el mismo token con la clave compartida
    @Bean
    public RequestInterceptor reenviarIdentidad() {
        return template -> {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth instanceof JwtAuthenticationToken jwtAuth) {
                template.header("Authorization", "Bearer " + jwtAuth.getToken().getTokenValue());
            }
        };
    }
}
