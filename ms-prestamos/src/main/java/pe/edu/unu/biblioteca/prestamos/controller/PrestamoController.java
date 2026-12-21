package pe.edu.unu.biblioteca.prestamos.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import pe.edu.unu.biblioteca.prestamos.dto.*;
import pe.edu.unu.biblioteca.prestamos.exception.DatoInvalidoException;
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

    // CU-11: el lector solicita el libro desde el portal (sin pasar por el bibliotecario)
    @PostMapping
    public ResponseEntity<SolicitudResponse> solicitar(@Valid @RequestBody SolicitudRequest request) {
        UsuarioActual lector = usuarioActual.requerirLector();
        return ResponseEntity.status(HttpStatus.CREATED).body(prestamoService.solicitar(lector.usuCodigo(), request.isbn()));
    }

    // El lector cancela una solicitud que aún no recogió
    @PatchMapping("/{id}/cancelar")
    public ResponseEntity<Void> cancelar(@PathVariable Integer id) {
        UsuarioActual lector = usuarioActual.requerirLector();
        prestamoService.cancelar(id, lector.usuCodigo());
        return ResponseEntity.noContent().build();
    }

    // CU-12 (pasos 1–3): el bibliotecario busca la solicitud por el código que muestra el lector
    @GetMapping("/recojo/{codigo}")
    public RecojoResponse buscarPorCodigoRecojo(@PathVariable String codigo) {
        usuarioActual.requerirBibliotecario();
        if (!codigo.matches("R-\\d{6}")) {
            throw new DatoInvalidoException("CODIGO_RECOJO_INVALIDO", "El código de recojo debe tener el formato R-000123");
        }
        return prestamoService.buscarPorCodigoRecojo(codigo);
    }

    // CU-12: entrega con verificación de identidad (RN10); desde aquí corre el plazo del préstamo
    @PostMapping("/{id}/entrega")
    public PrestamoResponse entregar(@PathVariable Integer id, @Valid @RequestBody EntregaRequest request) {
        UsuarioActual bibliotecario = usuarioActual.requerirBibliotecario();
        return prestamoService.entregar(id, request.documento(), bibliotecario.usuCodigo());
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

    // Mostrador: lector + situación en una sola llamada (copia local, sin ms-usuarios)
    @GetMapping("/lector/{codigoUniversitario}")
    public AtencionResponse atencion(@PathVariable String codigoUniversitario) {
        usuarioActual.requerirBibliotecario();
        return consultaService.atencion(codigoUniversitario);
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
