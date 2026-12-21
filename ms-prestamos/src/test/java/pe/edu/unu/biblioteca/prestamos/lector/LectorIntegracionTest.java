package pe.edu.unu.biblioteca.prestamos.lector;

import javax.crypto.SecretKey;
import pe.edu.unu.biblioteca.prestamos.support.FirmaDePrueba;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import pe.edu.unu.biblioteca.prestamos.entity.Lector;
import pe.edu.unu.biblioteca.prestamos.repository.LectorRepository;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

// La copia local del lector se llena SIN llamar a ms-usuarios: con el JWT y con los eventos de RabbitMQ.
// Usa la BD de Docker (localhost:3309) y RabbitMQ (localhost:5672); borra lo que crea.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class LectorIntegracionTest {

    static final int NUEVO_POR_TOKEN = 9001;
    static final int NUEVO_POR_EVENTO = 9002;

    @Value("${local.server.port}") int puerto;
    @Value("${eventos.exchange}") String exchange;
    @Autowired SecretKey jwtClave;
    @Autowired LectorRepository repositorio;
    @Autowired RabbitTemplate rabbitTemplate;

    final HttpClient http = HttpClient.newHttpClient();

    @AfterEach
    void limpiar() {
        repositorio.deleteAllById(List.of(NUEVO_POR_TOKEN, NUEVO_POR_EVENTO));
    }

    // Mismos claims que emite ms-usuarios desde el rediseño
    private String token(int usuCodigo) {
        Instant ahora = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("ms-usuarios").issuedAt(ahora).expiresAt(ahora.plus(1, ChronoUnit.HOURS))
                .subject(String.valueOf(usuCodigo))
                .claim("rol", "ALUMNO")
                .claim("codigoUniversitario", "2026009001")
                .claim("nombre", "Nora Quispe").claim("nombres", "Nora").claim("apellidos", "Quispe")
                .claim("correo", "nora.quispe@unu.edu.pe")
                .build();
        return FirmaDePrueba.con(jwtClave).encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    @Test
    void unLectorNuevoConsultaSusPrestamosSinQueMsUsuariosResponda() throws Exception {
        assertThat(repositorio.findById(NUEVO_POR_TOKEN)).isEmpty();

        HttpResponse<String> r = http.send(HttpRequest.newBuilder(
                        URI.create("http://localhost:" + puerto + "/api/prestamos/usuario/" + NUEVO_POR_TOKEN))
                .header("Authorization", "Bearer " + token(NUEVO_POR_TOKEN)).GET().build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

        assertThat(r.statusCode()).isEqualTo(200);
        assertThat(r.body()).contains("Nora Quispe");
        Lector l = repositorio.findById(NUEVO_POR_TOKEN).orElseThrow();
        assertThat(l.getCorreo()).isEqualTo("nora.quispe@unu.edu.pe");
        assertThat(l.getActivo()).isTrue();
    }

    @Test
    void elEventoDeMsUsuariosLlegaPorRabbitYActualizaLaCopia() throws Exception {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress("localhost", 5672), 1000);
        } catch (Exception e) {
            assumeTrue(false, "RabbitMQ no responde en localhost:5672; se omite la prueba");
        }
        String json = """
                {"eventoId":"6f1c1d3e-0000-4000-8000-000000009002","tipo":"USUARIO_DESACTIVADO",
                 "fecha":"2026-12-20T10:00:00","usuCodigo":9002,"codigoUniversitario":"2026009002",
                 "dni":"79009002","nombres":"Raúl","apellidos":"Tello","correo":"raul.tello@unu.edu.pe",
                 "tipoUsuario":"DOCENTE","activo":false}
                """;
        rabbitTemplate.send(exchange, "usuario.desactivado", MessageBuilder.withBody(json.getBytes(StandardCharsets.UTF_8))
                .setContentType(MessageProperties.CONTENT_TYPE_JSON).build());

        Lector l = null;
        for (int i = 0; i < 50 && l == null; i++) {   // el listener corre en otro hilo: hasta 10 s
            Thread.sleep(200);
            l = repositorio.findById(NUEVO_POR_EVENTO).orElse(null);
        }
        assertThat(l).isNotNull();
        assertThat(l.getActivo()).isFalse();
        assertThat(l.getDni()).isEqualTo("79009002");
        assertThat(l.getTipo()).isEqualTo("DOCENTE");
    }
}
