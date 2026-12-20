package pe.edu.unu.biblioteca.libros.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import pe.edu.unu.biblioteca.libros.dto.*;
import pe.edu.unu.biblioteca.libros.service.CatalogoService;
import pe.edu.unu.biblioteca.libros.service.LibroGestionService;
import pe.edu.unu.biblioteca.libros.service.LibroService;

@RestController
@RequestMapping("/api/libros")
@RequiredArgsConstructor
public class LibroController {

    private final LibroService libroService;
    private final CatalogoService catalogoService;
    private final LibroGestionService libroGestionService;

    // CU-02: catálogo paginado de 10 en 10
    @GetMapping
    public PaginaResponse<LibroCatalogoResponse> buscar(@RequestParam(required = false) String q,
                                                        @RequestParam(required = false) Integer categoria,
                                                        @RequestParam(defaultValue = "0") int page) {
        return catalogoService.buscar(q, categoria, page);
    }

    @GetMapping("/isbn/{isbn}")
    public LibroResponse obtenerPorIsbn(@PathVariable String isbn) {
        return libroService.obtenerPorIsbn(isbn);
    }

    @GetMapping("/{id}")
    public LibroResponse obtenerPorId(@PathVariable Integer id) {
        return libroService.obtenerPorId(id);
    }

    // CU-04 (bibliotecario)
    @PostMapping
    public ResponseEntity<LibroCatalogoResponse> registrar(@Valid @RequestBody LibroRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(libroGestionService.registrar(request));
    }

    @PutMapping("/{id}")
    public LibroCatalogoResponse actualizar(@PathVariable Integer id, @Valid @RequestBody LibroRequest request) {
        return libroGestionService.actualizar(id, request);
    }

    // RN08 al dar de baja
    @PatchMapping("/{id}/estado")
    public LibroCatalogoResponse cambiarEstado(@PathVariable Integer id, @Valid @RequestBody EstadoRequest request) {
        return libroGestionService.cambiarEstado(id, request.activo());
    }

    // Solo ms-prestamos (rol SERVICIO, ver SecurityConfig)
    @PatchMapping("/{id}/stock")
    public LibroResponse actualizarStock(@PathVariable Integer id, @Valid @RequestBody StockRequest request) {
        return libroService.actualizarStock(id, request.operacion());
    }
}
