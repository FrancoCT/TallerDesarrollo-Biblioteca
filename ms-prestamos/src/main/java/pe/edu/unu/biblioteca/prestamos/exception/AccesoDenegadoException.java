package pe.edu.unu.biblioteca.prestamos.exception;

import org.springframework.http.HttpStatus;

// El usuario intenta operar sobre un recurso que no es suyo -> 403
public class AccesoDenegadoException extends ApiException {
    public AccesoDenegadoException(String codigo, String mensaje) {
        super(HttpStatus.FORBIDDEN, codigo, mensaje);
    }
}
