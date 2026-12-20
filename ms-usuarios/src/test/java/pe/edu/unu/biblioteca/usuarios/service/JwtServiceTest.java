package pe.edu.unu.biblioteca.usuarios.service;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import pe.edu.unu.biblioteca.usuarios.entity.TipoUsuario;
import pe.edu.unu.biblioteca.usuarios.entity.Usuario;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Sin Spring: clave, encoder y decoder se crean igual que en SecurityConfig
class JwtServiceTest {

    static final ZoneId LIMA = ZoneId.of("America/Lima");
    // Reloj real truncado a segundos: el decoder rechaza tokens vencidos
    final Clock clock = Clock.fixed(Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS), LIMA);

    private static SecretKey clave(String secreto) {
        return new SecretKeySpec(secreto.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    private static JwtDecoder decoder(SecretKey clave) {
        return NimbusJwtDecoder.withSecretKey(clave).macAlgorithm(MacAlgorithm.HS256).build();
    }

    private static JwtService servicio(SecretKey clave, Clock clock) {
        return new JwtService(new NimbusJwtEncoder(new ImmutableSecret<>(clave)), clock, 480);
    }

    private static Usuario ana() {
        Usuario u = new Usuario();
        u.setCodigo(2);
        u.setCodigoUniversitario("2021000002");
        u.setNombres("Ana");
        u.setApellidos("Ríos");
        u.setCorreo("ana.rios@gmail.com");
        u.setTipo(TipoUsuario.ALUMNO);
        return u;
    }

    @Test
    void tokenGeneradoSeDecodificaConLosClaimsEsperados() {
        SecretKey clave = clave("biblioteca-unu-2026-clave-secreta-compartida-hs256");
        JwtService service = servicio(clave, clock);

        Jwt jwt = decoder(clave).decode(service.generar(ana()));

        assertThat(jwt.getSubject()).isEqualTo("2");
        assertThat(jwt.getClaimAsString("rol")).isEqualTo("ALUMNO");
        assertThat(jwt.getClaimAsString("iss")).isEqualTo("ms-usuarios");
        assertThat(jwt.getClaimAsString("codigoUniversitario")).isEqualTo("2021000002");
        assertThat(jwt.getClaimAsString("nombre")).isEqualTo("Ana Ríos");
        // Datos para la copia local del lector en ms-prestamos
        assertThat(jwt.getClaimAsString("nombres")).isEqualTo("Ana");
        assertThat(jwt.getClaimAsString("apellidos")).isEqualTo("Ríos");
        assertThat(jwt.getClaimAsString("correo")).isEqualTo("ana.rios@gmail.com");
        assertThat(jwt.getIssuedAt()).isEqualTo(clock.instant());
        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofMinutes(480));
        assertThat(service.segundosDeVigencia()).isEqualTo(28800);
    }

    @Test
    void tokenFirmadoConOtraClaveEsRechazado() {
        JwtService otroEmisor = servicio(clave("otra-clave-distinta-de-al-menos-32-caracteres"), clock);
        JwtDecoder decoder = decoder(clave("biblioteca-unu-2026-clave-secreta-compartida-hs256"));

        String token = otroEmisor.generar(ana());

        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
    }
}
