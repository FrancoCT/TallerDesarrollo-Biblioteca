package pe.edu.unu.biblioteca.usuarios.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import pe.edu.unu.biblioteca.usuarios.client.dto.PendientesDto;

@FeignClient(name = "ms-prestamos", url = "${clientes.prestamos.url}")
public interface PrestamosClient {

    @GetMapping("/api/prestamos/usuario/{id}/pendientes")
    PendientesDto pendientes(@PathVariable("id") Integer usuCodigo);
}
