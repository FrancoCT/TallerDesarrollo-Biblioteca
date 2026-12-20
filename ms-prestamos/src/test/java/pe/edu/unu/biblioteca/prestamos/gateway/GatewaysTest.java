package pe.edu.unu.biblioteca.prestamos.gateway;

import feign.FeignException;
import feign.Request;
import feign.Response;
import feign.RetryableException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pe.edu.unu.biblioteca.prestamos.client.LibroClient;
import pe.edu.unu.biblioteca.prestamos.client.dto.LibroDto;
import pe.edu.unu.biblioteca.prestamos.client.dto.StockRequest;
import pe.edu.unu.biblioteca.prestamos.exception.AccesoDenegadoException;
import pe.edu.unu.biblioteca.prestamos.exception.RecursoNoEncontradoException;
import pe.edu.unu.biblioteca.prestamos.exception.ReglaNegocioException;
import pe.edu.unu.biblioteca.prestamos.exception.ServicioNoDisponibleException;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
// Solo queda el gateway de ms-libros: los datos del lector ahora salen de la copia local (LectorServiceTest)
class GatewaysTest {

    @Mock LibroClient libroClient;
    @InjectMocks LibroGateway libroGateway;

    // Construye una FeignException real con el código HTTP indicado
    private static FeignException feignError(int status) {
        Request request = Request.create(Request.HttpMethod.GET, "/test", Map.of(), null, StandardCharsets.UTF_8, null);
        Response response = Response.builder().status(status).reason("test").request(request).headers(Map.of()).build();
        return FeignException.errorStatus("test", response);
    }

    @Test
    void msLibrosConError500Da503() {   // CP-12
        when(libroClient.obtenerPorIsbn(any())).thenThrow(feignError(500));
        assertThatThrownBy(() -> libroGateway.obtenerPorIsbn("9786071503147"))
                .isInstanceOf(ServicioNoDisponibleException.class)
                .hasMessageContaining("Servicio no disponible, intente nuevamente");
    }

    @Test
    void libroExistenteSeDevuelve() {
        LibroDto dto = new LibroDto(1, "9786071503147", "Ingeniería del software", "Pressman", "EST-04-B", 3, 2, true);
        when(libroClient.obtenerPorIsbn("9786071503147")).thenReturn(dto);
        assertThat(libroGateway.obtenerPorIsbn("9786071503147").stockDisponible()).isEqualTo(2);
    }

    @Test
    void descontarSinStockDaRN03() {   // CP-13
        doThrow(feignError(409)).when(libroClient).actualizarStock(eq(1), any(StockRequest.class));
        assertThatThrownBy(() -> libroGateway.descontarStock(1))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessageContaining("Libro no disponible")
                .extracting("codigo").isEqualTo("RN03");
    }

    @Test
    void libroPorIdInexistenteDa404() {
        when(libroClient.obtenerPorId(99)).thenThrow(feignError(404));
        assertThatThrownBy(() -> libroGateway.obtenerPorId(99))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .extracting("codigo").isEqualTo("LIBRO_NO_ENCONTRADO");
    }

    @Test
    void reponerEnviaOperacionReponer() {
        libroGateway.reponerStock(1);
        verify(libroClient).actualizarStock(1, StockRequest.reponer());
    }

    @Test
    void msLibrosConError403DaAccesoDenegado() {
        when(libroClient.obtenerPorId(1)).thenThrow(feignError(403));
        assertThatThrownBy(() -> libroGateway.obtenerPorId(1))
                .isInstanceOf(AccesoDenegadoException.class)
                .extracting("codigo").isEqualTo("ACCESO_DENEGADO_SERVICIO");
    }
}
