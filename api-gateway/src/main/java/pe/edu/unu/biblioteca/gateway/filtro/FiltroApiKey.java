package pe.edu.unu.biblioteca.gateway.filtro;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

// Cabecera de seguridad obligatoria: sin "X-API-KEY: clave2026" las rutas protegidas responden 403 Forbidden
// y la petición NUNCA llega al microservicio. Corre antes que el enrutamiento (máxima prioridad).
@Component
public class FiltroApiKey implements WebFilter, Ordered {

    public static final String CABECERA = "X-API-KEY";

    private final byte[] clave;
    private final List<PathPattern> rutasProtegidas;

    public FiltroApiKey(@Value("${gateway.api-key}") String clave,
                        @Value("${gateway.rutas-protegidas}") List<String> rutas) {
        this.clave = clave.getBytes(StandardCharsets.UTF_8);
        this.rutasProtegidas = rutas.stream().map(PathPatternParser.defaultInstance::parse).toList();
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        var peticion = exchange.getRequest();
        boolean protegida = rutasProtegidas.stream().anyMatch(p -> p.matches(peticion.getPath().pathWithinApplication()));
        if (!protegida || HttpMethod.OPTIONS.equals(peticion.getMethod()) || claveValida(peticion.getHeaders().getFirst(CABECERA))) {
            return chain.filter(exchange);
        }
        return rechazar(exchange.getResponse());
    }

    // Comparación en tiempo constante: no deja adivinar la clave midiendo cuánto tarda la respuesta
    private boolean claveValida(String recibida) {
        return recibida != null && MessageDigest.isEqual(clave, recibida.getBytes(StandardCharsets.UTF_8));
    }

    private Mono<Void> rechazar(ServerHttpResponse respuesta) {
        respuesta.setStatusCode(HttpStatus.FORBIDDEN);
        respuesta.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        String cuerpo = "{\"estado\":403,\"error\":\"Forbidden\",\"mensaje\":\"Falta la cabecera X-API-KEY o no es válida\"}";
        DataBuffer buffer = respuesta.bufferFactory().wrap(cuerpo.getBytes(StandardCharsets.UTF_8));
        return respuesta.writeWith(Mono.just(buffer));
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}
