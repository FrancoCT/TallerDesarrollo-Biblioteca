package pe.edu.unu.biblioteca.usuarios.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;

// Seguridad con JWT HS256 (RNF05). Sin sesiones: cada petición trae su token.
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
    public JwtEncoder jwtEncoder(SecretKey jwtClave) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(jwtClave));
    }

    @Bean
    public JwtDecoder jwtDecoder(SecretKey jwtClave) {
        return NimbusJwtDecoder.withSecretKey(jwtClave).macAlgorithm(MacAlgorithm.HS256).build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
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
                // Autoservicio: ingresar, registrarse, verificar el correo y recuperar la contraseña
                .requestMatchers(HttpMethod.POST, "/api/auth/**").permitAll()
                // El bibliotecario no crea cuentas de lectores: las consulta, las activa/desactiva y da de alta a otros bibliotecarios
                .requestMatchers(HttpMethod.GET, "/api/usuarios/codigo/**").hasRole("BIBLIOTECARIO")
                .requestMatchers(HttpMethod.GET, "/api/usuarios").hasRole("BIBLIOTECARIO")
                .requestMatchers(HttpMethod.PATCH, "/api/usuarios/*/estado").hasRole("BIBLIOTECARIO")
                .requestMatchers(HttpMethod.POST, "/api/usuarios/bibliotecarios").hasRole("BIBLIOTECARIO")
                // GET /api/usuarios/{id} y PATCH /{id}/password: autenticado; el controlador verifica que sea el propio usuario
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
