package pe.edu.unu.biblioteca.prestamos.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

// Token con rol SERVICIO para llamar a ms-usuarios / ms-libros cuando no hay un usuario con sesión
// (tareas programadas de la Fase 7). Se reutiliza hasta 1 minuto antes de vencer.
@Component
public class TokenServicio {

    private final JwtEncoder jwtEncoder;
    private final Clock clock;
    private final long minutos;
    private String token;
    private Instant expira;

    public TokenServicio(JwtEncoder jwtEncoder, Clock clock, @Value("${jwt.servicio-minutos}") long minutos) {
        this.jwtEncoder = jwtEncoder;
        this.clock = clock;
        this.minutos = minutos;
    }

    public synchronized String obtener() {
        Instant ahora = clock.instant();
        if (token == null || ahora.isAfter(expira.minusSeconds(60))) {
            expira = ahora.plus(minutos, ChronoUnit.MINUTES);
            JwtClaimsSet claims = JwtClaimsSet.builder()
                    .issuer("ms-prestamos")
                    .issuedAt(ahora)
                    .expiresAt(expira)
                    .subject("0")
                    .claim("rol", "SERVICIO")
                    .build();
            token = jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                    .getTokenValue();
        }
        return token;
    }
}
