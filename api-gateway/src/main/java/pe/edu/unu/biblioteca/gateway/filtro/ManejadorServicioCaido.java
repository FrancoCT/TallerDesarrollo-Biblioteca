package pe.edu.unu.biblioteca.gateway.filtro;

import io.netty.channel.ConnectTimeoutException;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.support.ServerWebExchangeUtils;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.boot.webflux.error.ErrorWebExceptionHandler;
import reactor.core.publisher.Mono;

import java.net.ConnectException;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeoutException;

// Si el microservicio de una ruta está apagado o no contesta, el gateway responde 503 Service Unavailable
// con un JSON claro (en vez de un 500 genérico). El cliente sabe que el problema es temporal.
@Component
@Order(-2)   // antes que el manejador de errores por defecto de Spring Boot
public class ManejadorServicioCaido implements ErrorWebExceptionHandler {

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable error) {
        if (!servicioNoDisponible(error) || exchange.getResponse().isCommitted()) {
            return Mono.error(error);   // otros errores: los atiende el manejador normal
        }
        Route ruta = exchange.getAttribute(ServerWebExchangeUtils.GATEWAY_ROUTE_ATTR);
        String servicio = ruta != null ? ruta.getId() : "el servicio";
        ServerHttpResponse respuesta = exchange.getResponse();
        respuesta.setStatusCode(HttpStatus.SERVICE_UNAVAILABLE);
        respuesta.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        String cuerpo = "{\"estado\":503,\"error\":\"Service Unavailable\",\"mensaje\":\"" + servicio
                + " no está disponible en este momento. Intente más tarde.\"}";
        DataBuffer buffer = respuesta.bufferFactory().wrap(cuerpo.getBytes(StandardCharsets.UTF_8));
        return respuesta.writeWith(Mono.just(buffer));
    }

    // Conexión rechazada, nombre que ya no resuelve (contenedor apagado) o tiempo agotado
    static boolean servicioNoDisponible(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            if (t instanceof ConnectException || t instanceof UnknownHostException
                    || t instanceof ConnectTimeoutException || t instanceof TimeoutException) {
                return true;
            }
            if (t instanceof ResponseStatusException r && r.getStatusCode().value() == 504) {
                return true;
            }
        }
        return false;
    }
}
