package pe.edu.unu.biblioteca.prestamos.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.context.ActiveProfiles;

import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;

// Seguridad de punta a punta (RNF05) con clientes simulados y la BD de Docker (solo lecturas)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("simulado")
class SeguridadIntegracionTest {

    @Value("${local.server.port}")
    int puerto;

    @Autowired
    JwtEncoder jwtEncoder;

    final HttpClient http = HttpClient.newHttpClient();

    // Token con los mismos claims que emite ms-usuarios
    private String token(JwtEncoder encoder, int usuCodigo, String rol, Instant emitido) {
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("ms-usuarios")
                .issuedAt(emitido)
                .expiresAt(emitido.plus(1, ChronoUnit.HOURS))
                .subject(String.valueOf(usuCodigo))
                .claim("rol", rol)
                .build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    private String token(int usuCodigo, String rol) {
        return token(jwtEncoder, usuCodigo, rol, Instant.now());
    }

    private HttpResponse<String> get(String ruta, String token) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + puerto + ruta)).GET();
        if (token != null) {
            b.header("Authorization", "Bearer " + token);
        }
        return http.send(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    @Test
    void elBibliotecarioVeLosVencidos() throws Exception {
        assertThat(get("/api/prestamos/vencidos", token(1, "BIBLIOTECARIO")).statusCode()).isEqualTo(200);
    }

    @Test
    void elAlumnoNoVeLosVencidos() throws Exception {
        HttpResponse<String> r = get("/api/prestamos/vencidos", token(2, "ALUMNO"));
        assertThat(r.statusCode()).isEqualTo(403);
        assertThat(r.body()).contains("\"codigo\":\"ACCESO_DENEGADO\"");
    }

    @Test
    void elAlumnoVeSusPropiosPrestamos() throws Exception {
        assertThat(get("/api/prestamos/usuario/2", token(2, "ALUMNO")).statusCode()).isEqualTo(200);
    }

    @Test
    void elAlumnoNoVePrestamosAjenos() throws Exception {
        HttpResponse<String> r = get("/api/prestamos/usuario/4", token(2, "ALUMNO"));
        assertThat(r.statusCode()).isEqualTo(403);
        assertThat(r.body()).contains("\"codigo\":\"ACCESO_AJENO\"");
    }

    @Test
    void sinTokenDevuelve401() throws Exception {
        HttpResponse<String> r = get("/api/prestamos/vencidos", null);
        assertThat(r.statusCode()).isEqualTo(401);
        assertThat(r.body()).contains("\"codigo\":\"NO_AUTENTICADO\"");
    }

    @Test
    void tokenFirmadoConOtraClaveDevuelve401() throws Exception {
        JwtEncoder otro = new NimbusJwtEncoder(new ImmutableSecret<>(new SecretKeySpec(
                "otra-clave-distinta-de-la-compartida-2026".getBytes(StandardCharsets.UTF_8), "HmacSHA256")));
        HttpResponse<String> r = get("/api/prestamos/vencidos", token(otro, 1, "BIBLIOTECARIO", Instant.now()));
        assertThat(r.statusCode()).isEqualTo(401);
        assertThat(r.body()).contains("\"codigo\":\"NO_AUTENTICADO\"");
    }

    @Test
    void tokenVencidoDevuelve401() throws Exception {
        // Emitido hace 2 horas: venció hace 1 hora
        String vencido = token(jwtEncoder, 1, "BIBLIOTECARIO", Instant.now().minus(2, ChronoUnit.HOURS));
        HttpResponse<String> r = get("/api/prestamos/vencidos", vencido);
        assertThat(r.statusCode()).isEqualTo(401);
        assertThat(r.body()).contains("\"codigo\":\"NO_AUTENTICADO\"");
    }

    @Test
    void elBibliotecarioConsultaPendientes() throws Exception {   // RN08, usuario 4 de 02_datos_prueba.sql
        HttpResponse<String> r = get("/api/prestamos/usuario/4/pendientes", token(1, "BIBLIOTECARIO"));
        assertThat(r.statusCode()).isEqualTo(200);
        assertThat(r.body()).contains("\"prestamosActivos\":3");
    }
}
