package pe.edu.unu.biblioteca.prestamos.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import pe.edu.unu.biblioteca.prestamos.lector.LectorService;
import pe.edu.unu.biblioteca.prestamos.lector.SincronizarLectorFiltro;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;

// Seguridad con el JWT HS256 que emite ms-usuarios (RNF05). Sin sesiones: cada petición trae su token.
@Configuration
public class SecurityConfig {

    @Bean
    public SecretKey jwtClave(@Value("${jwt.secreto}") String secreto) {
        byte[] bytes = secreto.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalStateException("jwt.secreto debe tener al menos 32 caracteres (HS256)");
        }
        return new SecretKeySpec(bytes, "HmacSHA256");
    }

    // Solo para firmar el token de servicio (TokenServicio) con el que se llama a ms-libros
    @Bean
    public JwtEncoder jwtEncoder(SecretKey jwtClave) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(jwtClave));
    }

    @Bean
    public JwtDecoder jwtDecoder(SecretKey jwtClave) {
        return NimbusJwtDecoder.withSecretKey(jwtClave).macAlgorithm(MacAlgorithm.HS256).build();
    }

    // El claim "rol" se convierte en la autoridad ROLE_<rol>
    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter roles = new JwtGrantedAuthoritiesConverter();
        roles.setAuthoritiesClaimName("rol");
        roles.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(roles);
        return converter;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, JwtAuthenticationConverter converter,
                                           RespuestasSeguridad respuestas, LectorService lectores) throws Exception {
        http
            .csrf(csrf -> csrf.disable())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                // Bibliotecario
                .requestMatchers(HttpMethod.POST, "/api/prestamos").hasRole("BIBLIOTECARIO")
                .requestMatchers(HttpMethod.PUT, "/api/prestamos/*/devolucion").hasRole("BIBLIOTECARIO")
                .requestMatchers(HttpMethod.GET, "/api/prestamos/vencidos").hasRole("BIBLIOTECARIO")
                .requestMatchers(HttpMethod.GET, "/api/prestamos/reportes/**").hasRole("BIBLIOTECARIO")
                .requestMatchers(HttpMethod.GET, "/api/prestamos/usuario/*/pendientes").hasRole("BIBLIOTECARIO")
                .requestMatchers(HttpMethod.GET, "/api/reservas/codigo/**").hasRole("BIBLIOTECARIO")
                .requestMatchers(HttpMethod.POST, "/api/reservas/*/entrega").hasRole("BIBLIOTECARIO")
                // Lector
                .requestMatchers(HttpMethod.POST, "/api/reservas").hasAnyRole("ALUMNO", "DOCENTE")
                .requestMatchers(HttpMethod.GET, "/api/reservas/mias").hasAnyRole("ALUMNO", "DOCENTE")
                .requestMatchers(HttpMethod.PATCH, "/api/reservas/*/cancelar").hasAnyRole("ALUMNO", "DOCENTE")
                // GET /api/prestamos/usuario/{id}: autenticado; el controlador verifica propietario o bibliotecario
                .anyRequest().authenticated())
            .oauth2ResourceServer(oauth -> oauth
                .jwt(jwt -> jwt.jwtAuthenticationConverter(converter))
                .authenticationEntryPoint(respuestas))
            // Después de validar el token: completa la copia local del lector con los datos del JWT
            .addFilterAfter(new SincronizarLectorFiltro(lectores), BearerTokenAuthenticationFilter.class)
            .exceptionHandling(e -> e
                .authenticationEntryPoint(respuestas)
                .accessDeniedHandler(respuestas));
        return http.build();
    }
}
