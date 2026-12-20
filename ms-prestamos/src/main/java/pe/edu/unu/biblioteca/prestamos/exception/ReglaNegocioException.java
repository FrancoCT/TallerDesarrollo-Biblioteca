package pe.edu.unu.biblioteca.prestamos.exception;

import org.springframework.http.HttpStatus;

// Se incumple una regla de negocio (RN01..RN10) -> 409
public class ReglaNegocioException extends ApiException {
    public ReglaNegocioException(String codigo, String mensaje) {
        super(HttpStatus.CONFLICT, codigo, mensaje);
    }
}
