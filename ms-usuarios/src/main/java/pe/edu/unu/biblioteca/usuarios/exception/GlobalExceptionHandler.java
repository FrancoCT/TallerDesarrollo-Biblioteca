package pe.edu.unu.biblioteca.usuarios.exception;

import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.List;

// Manejador global: todas las respuestas de error salen con el mismo formato (RNF04)
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ErrorResponse> manejarApi(ApiException ex) {
        return ResponseEntity.status(ex.getStatus())
                .body(ErrorResponse.de(ex.getStatus().value(), ex.getCodigo(), ex.getMessage()));
    }

    // Bean Validation en @RequestBody (RNF03) -> 400 con la lista de campos inválidos
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> manejarValidacion(MethodArgumentNotValidException ex) {
        List<ErrorResponse.CampoError> campos = ex.getBindingResult().getFieldErrors().stream()
                .map(e -> new ErrorResponse.CampoError(e.getField(), e.getDefaultMessage()))
                .toList();
        return ResponseEntity.badRequest().body(new ErrorResponse(400, "VALIDACION",
                "Hay datos inválidos en la solicitud", campos));
    }

    // JSON mal formado o tipos incorrectos -> 400
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> manejarJsonInvalido(HttpMessageNotReadableException ex) {
        return ResponseEntity.badRequest()
                .body(ErrorResponse.de(400, "JSON_INVALIDO", "El cuerpo de la solicitud no es válido"));
    }

    // Falta un parámetro (?desde=) o tiene formato inválido (fecha, número) -> 400
    @ExceptionHandler({MissingServletRequestParameterException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ErrorResponse> manejarParametro(Exception ex) {
        return ResponseEntity.badRequest()
                .body(ErrorResponse.de(400, "PARAMETRO_INVALIDO", "Falta un parámetro o tiene un formato inválido"));
    }

    // Ruta inexistente -> 404 (sin esto caería en el 500 genérico)
    @ExceptionHandler({NoHandlerFoundException.class, NoResourceFoundException.class})
    public ResponseEntity<ErrorResponse> manejarRutaInexistente(Exception ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ErrorResponse.de(404, "RUTA_NO_ENCONTRADA", "La ruta solicitada no existe"));
    }

    // Método HTTP no permitido (ej. GET donde va POST) -> 405
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> manejarMetodo(Exception ex) {
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                .body(ErrorResponse.de(405, "METODO_NO_PERMITIDO", "Método HTTP no permitido en esta ruta"));
    }

    // Interbloqueo que siguió tras los reintentos (dos cambios a la vez sobre los mismos usuarios) -> 409
    @ExceptionHandler(PessimisticLockingFailureException.class)
    public ResponseEntity<ErrorResponse> manejarConcurrencia(PessimisticLockingFailureException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ErrorResponse.de(409, "OPERACION_CONCURRENTE",
                        "Otra operación modificó estos datos al mismo tiempo; intente nuevamente"));
    }

    // Cualquier otro error -> 500 sin exponer detalles internos
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> manejarGeneral(Exception ex) {
        log.error("Error no controlado", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ErrorResponse.de(500, "ERROR_INTERNO", "Ocurrió un error inesperado"));
    }
}
