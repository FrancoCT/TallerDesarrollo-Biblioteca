package pe.edu.unu.biblioteca.prestamos.exception;

import org.springframework.http.HttpStatus;

// ms-usuarios o ms-libros no responde -> 503 (RNF07)
public class ServicioNoDisponibleException extends ApiException {
    public ServicioNoDisponibleException(String mensaje) {
        super(HttpStatus.SERVICE_UNAVAILABLE, "SERVICIO_NO_DISPONIBLE", mensaje);
    }
}
