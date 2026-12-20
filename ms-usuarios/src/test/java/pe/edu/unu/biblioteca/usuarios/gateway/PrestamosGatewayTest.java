package pe.edu.unu.biblioteca.usuarios.gateway;

import feign.FeignException;
import feign.Request;
import feign.RetryableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pe.edu.unu.biblioteca.usuarios.client.PrestamosClient;
import pe.edu.unu.biblioteca.usuarios.client.dto.PendientesDto;
import pe.edu.unu.biblioteca.usuarios.exception.ServicioNoDisponibleException;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PrestamosGatewayTest {

    @Mock PrestamosClient prestamosClient;

    PrestamosGateway gateway;

    @BeforeEach
    void setUp() {
        gateway = new PrestamosGateway(prestamosClient);
    }

    @Test
    void devuelveLosPendientes() {
        when(prestamosClient.pendientes(4)).thenReturn(new PendientesDto(4, 3, 0));

        assertThat(gateway.pendientes(4)).isEqualTo(new PendientesDto(4, 3, 0));
    }

    @Test
    void error500DeMsPrestamosDa503() {
        Request req = Request.create(Request.HttpMethod.GET, "/api/prestamos/usuario/4/pendientes", Map.of(), null,
                StandardCharsets.UTF_8, null);
        when(prestamosClient.pendientes(4)).thenThrow(new FeignException.InternalServerError("error", req, null, Map.of()));

        assertThatThrownBy(() -> gateway.pendientes(4))
                .isInstanceOf(ServicioNoDisponibleException.class)
                .hasFieldOrPropertyWithValue("codigo", "SERVICIO_NO_DISPONIBLE");
    }

    @Test
    void conexionRechazadaOTimeoutDa503() {
        when(prestamosClient.pendientes(6)).thenThrow(mock(RetryableException.class));

        assertThatThrownBy(() -> gateway.pendientes(6))
                .isInstanceOf(ServicioNoDisponibleException.class);
    }
}
