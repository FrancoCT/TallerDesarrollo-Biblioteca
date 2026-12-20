package pe.edu.unu.biblioteca.usuarios.gateway;

import feign.FeignException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import pe.edu.unu.biblioteca.usuarios.client.PrestamosClient;
import pe.edu.unu.biblioteca.usuarios.client.dto.PendientesDto;
import pe.edu.unu.biblioteca.usuarios.exception.ServicioNoDisponibleException;

// Si ms-prestamos no responde (caído, lento o error), no se puede verificar RN08 -> 503
@Component
@RequiredArgsConstructor
public class PrestamosGateway {

    private final PrestamosClient prestamosClient;

    public PendientesDto pendientes(Integer usuCodigo) {
        try {
            return prestamosClient.pendientes(usuCodigo);
        } catch (FeignException e) {   // incluye RetryableException (conexión rechazada o timeout)
            throw new ServicioNoDisponibleException(
                    "No se pudo verificar los préstamos del lector: el servicio de préstamos no está disponible");
        }
    }
}
