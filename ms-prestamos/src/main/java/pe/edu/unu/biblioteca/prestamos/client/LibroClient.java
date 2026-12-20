package pe.edu.unu.biblioteca.prestamos.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.*;
import pe.edu.unu.biblioteca.prestamos.client.dto.LibroDto;
import pe.edu.unu.biblioteca.prestamos.client.dto.StockRequest;

// primary = false: con el perfil "simulado" el bean @Primary es LibroClientSimulado
@FeignClient(name = "ms-libros", url = "${clientes.libros.url}", primary = false)
public interface LibroClient {

    // Por ISBN (registro de préstamo)
    @GetMapping("/api/libros/isbn/{isbn}")
    LibroDto obtenerPorIsbn(@PathVariable("isbn") String isbn);

    // Por LibCodigo (reservas, consultas, reporte y eventos)
    @GetMapping("/api/libros/{id}")
    LibroDto obtenerPorId(@PathVariable("id") Integer libCodigo);

    @PatchMapping("/api/libros/{id}/stock")
    void actualizarStock(@PathVariable("id") Integer libCodigo, @RequestBody StockRequest request);
}
