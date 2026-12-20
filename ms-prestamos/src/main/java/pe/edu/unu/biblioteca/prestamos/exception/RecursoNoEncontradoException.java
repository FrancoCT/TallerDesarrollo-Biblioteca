package pe.edu.unu.biblioteca.prestamos.exception;

import org.springframework.http.HttpStatus;

// El registro no existe (aquí o en otro microservicio) -> 404
public class RecursoNoEncontradoException extends ApiException {
    public RecursoNoEncontradoException(String codigo, String mensaje) {
        super(HttpStatus.NOT_FOUND, codigo, mensaje);
    }
}
