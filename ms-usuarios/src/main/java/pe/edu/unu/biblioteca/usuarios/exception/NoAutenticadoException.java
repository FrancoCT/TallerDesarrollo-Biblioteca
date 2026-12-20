package pe.edu.unu.biblioteca.usuarios.exception;

import org.springframework.http.HttpStatus;

// No se identificó al usuario -> 401
public class NoAutenticadoException extends ApiException {
    public NoAutenticadoException(String mensaje) {
        super(HttpStatus.UNAUTHORIZED, "NO_AUTENTICADO", mensaje);
    }

    // Con código propio (ej. CUENTA_BLOQUEADA)
    public NoAutenticadoException(String codigo, String mensaje) {
        super(HttpStatus.UNAUTHORIZED, codigo, mensaje);
    }
}
