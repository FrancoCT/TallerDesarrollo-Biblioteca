package pe.edu.unu.biblioteca.usuarios.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import pe.edu.unu.biblioteca.usuarios.entity.Usuario;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

// Emite el JWT del usuario autenticado (CU-01)
@Service
public class JwtService {

    private final JwtEncoder jwtEncoder;
    private final Clock clock;
    private final long expiracionMinutos;

    public JwtService(JwtEncoder jwtEncoder, Clock clock,
                      @Value("${jwt.expiracion-minutos}") long expiracionMinutos) {
        this.jwtEncoder = jwtEncoder;
        this.clock = clock;
        this.expiracionMinutos = expiracionMinutos;
    }

    public String generar(Usuario u) {
        Instant ahora = clock.instant();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("ms-usuarios")
                .issuedAt(ahora)
                .expiresAt(ahora.plus(expiracionMinutos, ChronoUnit.MINUTES))
                .subject(String.valueOf(u.getCodigo()))
                .claim("rol", u.getTipo().name())
                .claim("codigoUniversitario", u.getCodigoUniversitario())
                .claim("nombre", u.getNombres() + " " + u.getApellidos())
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    public long segundosDeVigencia() {
        return expiracionMinutos * 60;
    }
}
