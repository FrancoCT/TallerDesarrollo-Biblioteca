package pe.edu.unu.biblioteca.prestamos.exception;

import java.util.List;

// Formato único de error de los 4 microservicios (RNF04)
public record ErrorResponse(int status, String codigo, String mensaje, List<CampoError> campos) {

    public record CampoError(String campo, String mensaje) { }

    public static ErrorResponse de(int status, String codigo, String mensaje) {
        return new ErrorResponse(status, codigo, mensaje, List.of());
    }
}
