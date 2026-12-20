package pe.edu.unu.biblioteca.prestamos.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import pe.edu.unu.biblioteca.prestamos.dto.*;
import pe.edu.unu.biblioteca.prestamos.exception.DatoInvalidoException;
import pe.edu.unu.biblioteca.prestamos.security.UsuarioActual;
import pe.edu.unu.biblioteca.prestamos.security.UsuarioActualProvider;
import pe.edu.unu.biblioteca.prestamos.service.ConsultaService;
import pe.edu.unu.biblioteca.prestamos.service.ReservaService;

import java.util.List;

@RestController
@RequestMapping("/api/reservas")
@RequiredArgsConstructor
public class ReservaController {

    private final ReservaService reservaService;
    private final ConsultaService consultaService;
    private final UsuarioActualProvider usuarioActual;

    // CU-11
    @PostMapping
    public ResponseEntity<ReservaResponse> reservar(@Valid @RequestBody ReservaRequest request) {
        UsuarioActual lector = usuarioActual.requerirLector();
        return ResponseEntity.status(HttpStatus.CREATED).body(reservaService.reservar(lector.usuCodigo(), request.isbn()));
    }

    @GetMapping("/mias")
    public List<MisPrestamosResponse.ReservaItem> mias() {
        UsuarioActual lector = usuarioActual.requerirLector();
        return consultaService.misReservas(lector.usuCodigo());
    }

    @PatchMapping("/{id}/cancelar")
    public ResponseEntity<Void> cancelar(@PathVariable Integer id) {
        UsuarioActual lector = usuarioActual.requerirLector();
        reservaService.cancelar(id, lector.usuCodigo());
        return ResponseEntity.noContent().build();
    }

    // CU-12 (pasos 1–3): el bibliotecario busca la reserva por su código
    @GetMapping("/codigo/{codigo}")
    public ReservaDetalleResponse buscar(@PathVariable String codigo) {
        usuarioActual.requerirBibliotecario();
        if (!codigo.matches("R-\\d{6}")) {
            throw new DatoInvalidoException("CODIGO_RESERVA_INVALIDO", "El código de reserva debe tener el formato R-000123");
        }
        return reservaService.buscarPorNumero(codigo);
    }

    // CU-12: entrega con verificación de identidad (RN10)
    @PostMapping("/{id}/entrega")
    public ResponseEntity<PrestamoResponse> entregar(@PathVariable Integer id, @Valid @RequestBody EntregaRequest request) {
        UsuarioActual bibliotecario = usuarioActual.requerirBibliotecario();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(reservaService.registrarEntrega(id, request.documento(), bibliotecario.usuCodigo()));
    }
}
