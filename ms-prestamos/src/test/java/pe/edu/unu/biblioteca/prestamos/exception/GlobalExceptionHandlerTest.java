package pe.edu.unu.biblioteca.prestamos.exception;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void reglaDeNegocioDa409ConFormatoEstandar() {   // RNF04
        ResponseEntity<ErrorResponse> r = handler.manejarApi(
                new ReglaNegocioException("RN01", "El lector alcanzó el máximo de 3 préstamos simultáneos"));
        assertThat(r.getStatusCode().value()).isEqualTo(409);
        assertThat(r.getBody().status()).isEqualTo(409);
        assertThat(r.getBody().codigo()).isEqualTo("RN01");
        assertThat(r.getBody().campos()).isEmpty();
    }

    @Test
    void servicioNoDisponibleDa503() {
        ResponseEntity<ErrorResponse> r = handler.manejarApi(new ServicioNoDisponibleException("caído"));
        assertThat(r.getStatusCode().value()).isEqualTo(503);
        assertThat(r.getBody().codigo()).isEqualTo("SERVICIO_NO_DISPONIBLE");
    }

    @Test
    void errorInesperadoDa500SinDetalles() {
        ResponseEntity<ErrorResponse> r = handler.manejarGeneral(new IllegalStateException("detalle interno"));
        assertThat(r.getStatusCode().value()).isEqualTo(500);
        assertThat(r.getBody().mensaje()).doesNotContain("detalle interno");
    }
}
