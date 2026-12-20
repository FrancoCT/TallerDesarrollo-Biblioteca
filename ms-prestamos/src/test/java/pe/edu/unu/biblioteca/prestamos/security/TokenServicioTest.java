package pe.edu.unu.biblioteca.prestamos.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TokenServicioTest {

    static final SecretKey CLAVE = new SecretKeySpec(
            "biblioteca-unu-2026-clave-secreta-compartida-hs256".getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    // El decodificador valida el vencimiento con el reloj real: se parte de "ahora"
    static final Instant AHORA = Instant.now();

    final JwtDecoder decoder = NimbusJwtDecoder.withSecretKey(CLAVE).macAlgorithm(MacAlgorithm.HS256).build();

    private TokenServicio tokenServicio(Clock clock) {
        return new TokenServicio(new NimbusJwtEncoder(new ImmutableSecret<>(CLAVE)), clock, 10);
    }

    // Reloj que devuelve "primero" en la 1.ª llamada y "segundo" en la 2.ª
    private Clock reloj(Instant primero, Instant segundo) {
        Clock clock = mock(Clock.class);
        when(clock.instant()).thenReturn(primero, segundo);
        return clock;
    }

    @Test
    void elTokenTieneRolServicioSujeto0YEmisorMsPrestamos() {
        Jwt jwt = decoder.decode(tokenServicio(Clock.fixed(AHORA, ZoneId.of("America/Lima"))).obtener());

        assertThat(jwt.getClaimAsString("rol")).isEqualTo("SERVICIO");
        assertThat(jwt.getSubject()).isEqualTo("0");
        assertThat(jwt.getClaimAsString("iss")).isEqualTo("ms-prestamos");
    }

    @Test
    void dosLlamadasSeguidasDevuelvenElMismoToken() {
        TokenServicio servicio = tokenServicio(reloj(AHORA, AHORA.plusSeconds(5)));

        assertThat(servicio.obtener()).isEqualTo(servicio.obtener());
    }

    @Test
    void conElRelojAdelantado10MinutosSeGeneraOtroToken() {
        TokenServicio servicio = tokenServicio(reloj(AHORA, AHORA.plusSeconds(600)));

        String primero = servicio.obtener();
        String segundo = servicio.obtener();

        assertThat(segundo).isNotEqualTo(primero);
    }
}
