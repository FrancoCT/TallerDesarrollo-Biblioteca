package pe.edu.unu.biblioteca.prestamos.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

// Excepción base: cada subclase define su código HTTP
@Getter
public abstract class ApiException extends RuntimeException {
    private final HttpStatus status;
    private final String codigo;

    protected ApiException(HttpStatus status, String codigo, String mensaje) {
        super(mensaje);
        this.status = status;
        this.codigo = codigo;
    }
}
