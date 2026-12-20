package pe.edu.unu.biblioteca.prestamos.exception;

import org.springframework.http.HttpStatus;

// Dato con formato inválido detectado en la lógica -> 400
public class DatoInvalidoException extends ApiException {
    public DatoInvalidoException(String codigo, String mensaje) {
        super(HttpStatus.BAD_REQUEST, codigo, mensaje);
    }
}
