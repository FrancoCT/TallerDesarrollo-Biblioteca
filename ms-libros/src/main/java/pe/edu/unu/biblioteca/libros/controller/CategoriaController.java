package pe.edu.unu.biblioteca.libros.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import pe.edu.unu.biblioteca.libros.dto.CategoriaRequest;
import pe.edu.unu.biblioteca.libros.dto.CategoriaResponse;
import pe.edu.unu.biblioteca.libros.dto.EstadoRequest;
import pe.edu.unu.biblioteca.libros.service.CategoriaService;

import java.util.List;

// RF04
@RestController
@RequestMapping("/api/categorias")
@RequiredArgsConstructor
public class CategoriaController {

    private final CategoriaService categoriaService;

    @GetMapping
    public List<CategoriaResponse> listar(@RequestParam(defaultValue = "false") boolean soloActivas) {
        return categoriaService.listar(soloActivas);
    }

    @PostMapping
    public ResponseEntity<CategoriaResponse> registrar(@Valid @RequestBody CategoriaRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(categoriaService.registrar(request));
    }

    @PutMapping("/{id}")
    public CategoriaResponse actualizar(@PathVariable Integer id, @Valid @RequestBody CategoriaRequest request) {
        return categoriaService.actualizar(id, request);
    }

    @PatchMapping("/{id}/estado")
    public CategoriaResponse cambiarEstado(@PathVariable Integer id, @Valid @RequestBody EstadoRequest request) {
        return categoriaService.cambiarEstado(id, request.activo());
    }
}
