package pe.edu.unu.biblioteca.prestamos.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import pe.edu.unu.biblioteca.prestamos.client.dto.UsuarioDto;

// primary = false: con el perfil "simulado" el bean @Primary es UsuarioClientSimulado
@FeignClient(name = "ms-usuarios", url = "${clientes.usuarios.url}", primary = false)
public interface UsuarioClient {

    // Por código universitario (registro de préstamo y reserva)
    @GetMapping("/api/usuarios/codigo/{codigo}")
    UsuarioDto obtenerPorCodigo(@PathVariable("codigo") String codigoUniversitario);

    // Por UsuCodigo (entrega de reserva, consultas y tareas programadas)
    @GetMapping("/api/usuarios/{id}")
    UsuarioDto obtenerPorId(@PathVariable("id") Integer usuCodigo);
}
