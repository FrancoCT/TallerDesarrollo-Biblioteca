package pe.edu.unu.biblioteca.prestamos.support;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import javax.crypto.SecretKey;

// ms-prestamos ya no firma tokens (fase 5: sin token de servicio). Los tests firman con la misma clave
// que ms-usuarios para simular los tokens que recibe el servicio.
public final class FirmaDePrueba {

    private FirmaDePrueba() { }

    public static JwtEncoder con(SecretKey clave) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(clave));
    }
}
