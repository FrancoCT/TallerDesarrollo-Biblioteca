package pe.edu.unu.biblioteca.prestamos.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import pe.edu.unu.biblioteca.prestamos.dto.*;
import pe.edu.unu.biblioteca.prestamos.security.UsuarioActual;
import pe.edu.unu.biblioteca.prestamos.security.UsuarioActualProvider;
import pe.edu.unu.biblioteca.prestamos.service.ConsultaService;
import pe.edu.unu.biblioteca.prestamos.service.PrestamoService;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/prestamos")
@RequiredArgsConstructor
public class PrestamoController {

    private final PrestamoService prestamoService;
    private final ConsultaService consultaService;
    private final UsuarioActualProvider usuarioActual;

    // CU-06
    @PostMapping
    public ResponseEntity<PrestamoResponse> registrar(@Valid @RequestBody PrestamoRequest request) {
        UsuarioActual bibliotecario = usuarioActual.requerirBibliotecario();
        PrestamoResponse r = prestamoService.registrarPrestamo(request.codigoUniversitario(), request.isbn(),
                bibliotecario.usuCodigo());
        return ResponseEntity.status(HttpStatus.CREATED).body(r);
    }

    // CU-07
    @PutMapping("/{id}/devolucion")
    public PrestamoResponse devolver(@PathVariable Integer id) {
        usuarioActual.requerirBibliotecario();
        return prestamoService.registrarDevolucion(id);
    }

    // CU-03 (el lector solo puede consultar su propio id)
    @GetMapping("/usuario/{id}")
    public MisPrestamosResponse porUsuario(@PathVariable Integer id) {
        usuarioActual.requerirPropietarioOBibliotecario(id);
        return consultaService.misPrestamos(id);
    }

    // RN08: consultado por ms-usuarios antes de desactivar a un lector (solo bibliotecario)
    @GetMapping("/usuario/{id}/pendientes")
    public PendientesResponse pendientes(@PathVariable Integer id) {
        usuarioActual.requerirBibliotecario();
        return consultaService.pendientes(id);
    }

    // CU-08
    @GetMapping("/vencidos")
    public List<VencidoResponse> vencidos() {
        usuarioActual.requerirBibliotecario();
        return consultaService.vencidos();
    }

    // CU-09
    @GetMapping("/reportes/mas-prestados")
    public List<LibroMasPrestadoResponse> masPrestados(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        usuarioActual.requerirBibliotecario();
        return consultaService.masPrestados(desde, hasta);
    }
}
