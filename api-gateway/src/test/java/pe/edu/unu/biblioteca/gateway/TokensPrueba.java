package pe.edu.unu.biblioteca.gateway;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;

// Tokens como los que emite ms-usuarios (HS256, iss = ms-usuarios, claim "rol"), firmados con la clave de pruebas
final class TokensPrueba {

    static final String SECRETO = "biblioteca-unu-2026-clave-secreta-compartida-hs256";

    private TokensPrueba() {}

    static String token(String sub, String rol) {
        return token(sub, rol, "ms-usuarios", Instant.now().plusSeconds(3600), SECRETO);
    }

    static String token(String sub, String rol, String emisor, Instant expira, String secreto) {
        try {
            JWTClaimsSet claims = new JWTClaimsSet.Builder().subject(sub).issuer(emisor)
                    .issueTime(new Date()).expirationTime(Date.from(expira)).claim("rol", rol).build();
            SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
            jwt.sign(new MACSigner(secreto.getBytes(StandardCharsets.UTF_8)));
            return jwt.serialize();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Ataque del paso 4: se cambia el payload (rol) sin conocer la clave y se conserva la firma original */
    static String manipulado(String token, String rolNuevo) {
        String[] partes = token.split("\\.");
        String payload = new String(Base64.getUrlDecoder().decode(partes[1]), StandardCharsets.UTF_8)
                .replaceAll("\"rol\":\"[A-Z]+\"", "\"rol\":\"" + rolNuevo + "\"");
        return partes[0] + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(payload.getBytes(StandardCharsets.UTF_8)) + "." + partes[2];
    }

    /** Ataque "alg: none": token sin firma */
    static String sinFirma(String sub, String rol) {
        Base64.Encoder b64 = Base64.getUrlEncoder().withoutPadding();
        String header = b64.encodeToString("{\"alg\":\"none\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        String payload = b64.encodeToString(("{\"sub\":\"" + sub + "\",\"iss\":\"ms-usuarios\",\"rol\":\"" + rol
                + "\",\"exp\":" + (Instant.now().getEpochSecond() + 3600) + "}").getBytes(StandardCharsets.UTF_8));
        return header + "." + payload + ".";
    }
}
