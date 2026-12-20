package pe.edu.unu.biblioteca.usuarios.exception;

import org.springframework.http.HttpStatus;

// ms-prestamos no responde -> 503 (RNF07)
public class ServicioNoDisponibleException extends ApiException {
    public ServicioNoDisponibleException(String mensaje) {
        super(HttpStatus.SERVICE_UNAVAILABLE, "SERVICIO_NO_DISPONIBLE", mensaje);
    }
}
