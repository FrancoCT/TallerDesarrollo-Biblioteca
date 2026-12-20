package pe.edu.unu.biblioteca.prestamos.simulado;

import feign.FeignException;
import feign.Request;
import feign.Response;

import java.nio.charset.StandardCharsets;
import java.util.Map;

// Crea FeignException reales (404, 409) para que los gateways las traduzcan igual que con los servicios reales
final class ErroresFeignSimulados {

    private ErroresFeignSimulados() { }

    static FeignException error(int status, String mensaje) {
        Request request = Request.create(Request.HttpMethod.GET, "/simulado", Map.of(), null, StandardCharsets.UTF_8, null);
        Response response = Response.builder().status(status).reason(mensaje).request(request).headers(Map.of()).build();
        return FeignException.errorStatus("simulado", response);
    }
}
