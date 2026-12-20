package pe.edu.unu.biblioteca.prestamos.exception;

import org.springframework.http.HttpStatus;

// No se identificó al usuario -> 401
public class NoAutenticadoException extends ApiException {
    public NoAutenticadoException(String mensaje) {
        super(HttpStatus.UNAUTHORIZED, "NO_AUTENTICADO", mensaje);
    }
}
