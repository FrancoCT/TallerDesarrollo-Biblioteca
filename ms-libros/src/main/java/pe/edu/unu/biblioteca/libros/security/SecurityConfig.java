package pe.edu.unu.biblioteca.libros.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;

// Seguridad con el JWT HS256 que emite ms-usuarios (RNF05). ms-libros solo valida tokens, no los emite.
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
                                           RespuestasSeguridad respuestas) throws Exception {
        http
            .csrf(csrf -> csrf.disable())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                // RN03: el stock solo lo modifica ms-prestamos con su token de servicio
                .requestMatchers(HttpMethod.PATCH, "/api/libros/*/stock").hasRole("SERVICIO")
                // Bibliotecario: gestión de libros (CU-04) y categorías (RF04)
                .requestMatchers(HttpMethod.POST, "/api/libros").hasRole("BIBLIOTECARIO")
                .requestMatchers(HttpMethod.PUT, "/api/libros/*").hasRole("BIBLIOTECARIO")
                .requestMatchers(HttpMethod.PATCH, "/api/libros/*/estado").hasRole("BIBLIOTECARIO")
                .requestMatchers(HttpMethod.POST, "/api/categorias").hasRole("BIBLIOTECARIO")
                .requestMatchers(HttpMethod.PUT, "/api/categorias/*").hasRole("BIBLIOTECARIO")
                .requestMatchers(HttpMethod.PATCH, "/api/categorias/*/estado").hasRole("BIBLIOTECARIO")
                // Consultas (catálogo, contrato y categorías): cualquier usuario con token válido
                .anyRequest().authenticated())
            .oauth2ResourceServer(oauth -> oauth
                .jwt(jwt -> jwt.jwtAuthenticationConverter(converter))
                .authenticationEntryPoint(respuestas))
            .exceptionHandling(e -> e
                .authenticationEntryPoint(respuestas)
                .accessDeniedHandler(respuestas));
        return http.build();
    }
}
