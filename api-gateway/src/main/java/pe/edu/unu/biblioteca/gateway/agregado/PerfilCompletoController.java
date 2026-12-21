package pe.edu.unu.biblioteca.gateway.agregado;

import io.netty.channel.ChannelOption;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import reactor.netty.http.client.HttpClient;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

// API Composition: una sola petición del cliente -> el gateway consulta EN PARALELO a ms-usuarios (datos del
// usuario) y a ms-prestamos (su situación de préstamos) y devuelve un único JSON.
// Degradación elegante: si ms-prestamos está caído o tarda, NO se responde 500: se devuelven los datos del
// usuario con "prestamos": "No disponible temporalmente".
@RestController
@RequestMapping("/api/gateway")
public class PerfilCompletoController {

    static final String NO_DISPONIBLE = "No disponible temporalmente";

    private final WebClient web;
    private final String usuarios;
    private final String prestamos;
    private final Duration espera;

    public PerfilCompletoController(@Value("${servicios.usuarios}") String usuarios,
                                    @Value("${servicios.prestamos}") String prestamos,
                                    @Value("${gateway.tiempo-espera}") Duration espera) {
        HttpClient http = HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, (int) espera.toMillis())
                .responseTimeout(espera);
        this.web = WebClient.builder().clientConnector(new ReactorClientHttpConnector(http)).build();
        this.usuarios = usuarios;
        this.prestamos = prestamos;
        this.espera = espera;
    }

    @GetMapping("/usuarios/{id}/perfil-completo")
    public Mono<ResponseEntity<Map<String, Object>>> perfilCompleto(
            @PathVariable Integer id,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String token) {

        Mono<Respuesta> usuario = consultar(usuarios + "/api/usuarios/" + id, token);
        Mono<Respuesta> situacion = consultar(prestamos + "/api/prestamos/usuario/" + id, token);

        // Mono.zip lanza las dos consultas a la vez y espera a ambas
        return Mono.zip(usuario, situacion).map(r -> combinar(r.getT1(), r.getT2()));
    }

    private ResponseEntity<Map<String, Object>> combinar(Respuesta usuario, Respuesta situacion) {
        if (usuario.caido()) {   // sin ms-usuarios no hay a quién mostrar: eso sí es un error
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("estado", 503, "mensaje", "ms-usuarios no disponible"));
        }
        if (!usuario.ok()) {     // 401, 403, 404...: se devuelve tal cual lo respondió ms-usuarios
            return ResponseEntity.status(usuario.estado()).body(usuario.comoMapa());
        }
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("usuario", usuario.datos());
        cuerpo.put("prestamos", situacion.ok() ? situacion.datos() : NO_DISPONIBLE);
        cuerpo.put("fuentes", Map.of(
                "ms-usuarios", "OK",
                "ms-prestamos", situacion.ok() ? "OK" : "NO DISPONIBLE"));
        return ResponseEntity.ok(cuerpo);
    }

    // try/except del laboratorio: cualquier fallo (servicio apagado, tiempo agotado) se convierte en "caído"
    private Mono<Respuesta> consultar(String url, String token) {
        return web.get().uri(url)
                .headers(h -> { if (token != null) h.set(HttpHeaders.AUTHORIZATION, token); })
                .exchangeToMono(r -> r.bodyToMono(Object.class)
                        .map(datos -> new Respuesta(r.statusCode().value(), datos))
                        .defaultIfEmpty(new Respuesta(r.statusCode().value(), null)))
                .timeout(espera)
                .onErrorResume(e -> Mono.just(Respuesta.CAIDO));
    }

    record Respuesta(int estado, Object datos) {
        static final Respuesta CAIDO = new Respuesta(0, null);

        boolean caido() { return estado == 0; }

        boolean ok() { return estado >= 200 && estado < 300; }

        @SuppressWarnings("unchecked")
        Map<String, Object> comoMapa() {
            return datos instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of("estado", estado);
        }
    }
}
