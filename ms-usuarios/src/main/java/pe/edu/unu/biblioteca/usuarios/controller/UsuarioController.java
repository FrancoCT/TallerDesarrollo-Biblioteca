package pe.edu.unu.biblioteca.usuarios.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import pe.edu.unu.biblioteca.usuarios.dto.*;
import pe.edu.unu.biblioteca.usuarios.entity.TipoUsuario;
import pe.edu.unu.biblioteca.usuarios.security.UsuarioActual;
import pe.edu.unu.biblioteca.usuarios.security.UsuarioActualProvider;
import pe.edu.unu.biblioteca.usuarios.service.AuthService;
import pe.edu.unu.biblioteca.usuarios.service.GestionUsuarioService;
import pe.edu.unu.biblioteca.usuarios.service.Reintentos;
import pe.edu.unu.biblioteca.usuarios.service.UsuarioConsultaService;

import java.util.List;

@RestController
@RequestMapping("/api/usuarios")
@RequiredArgsConstructor
public class UsuarioController {

    private final UsuarioConsultaService consultaService;
    private final UsuarioActualProvider usuarioActual;
    private final AuthService authService;
    private final GestionUsuarioService gestionService;

    // Contrato con ms-prestamos (registro de préstamo y reserva)
    @GetMapping("/codigo/{codigo}")
    public UsuarioResponse porCodigo(@PathVariable String codigo) {
        return consultaService.obtenerPorCodigo(codigo);
    }

    // Contrato con ms-prestamos (entrega de reserva, consultas, tareas programadas)
    @GetMapping("/{id}")
    public UsuarioResponse porId(@PathVariable Integer id) {
        usuarioActual.requerirPropietarioBibliotecarioOServicio(id);
        return consultaService.obtenerPorId(id);
    }

    // Primer ingreso o cambio voluntario: solo el propio usuario
    @PatchMapping("/{id}/password")
    public ResponseEntity<Void> cambiarPassword(@PathVariable Integer id, @Valid @RequestBody CambioPasswordRequest request) {
        usuarioActual.requerirPropietario(id);
        authService.cambiarPassword(id, request.passwordActual(), request.passwordNueva());
        return ResponseEntity.noContent().build();
    }

    // CU-05: listar / buscar (?tipo=ALUMNO&q=rios)
    @GetMapping
    public List<UsuarioResponse> listar(@RequestParam(required = false) TipoUsuario tipo,
                                        @RequestParam(required = false) String q) {
        return gestionService.listar(tipo, q);
    }

    @PostMapping
    public ResponseEntity<UsuarioCreadoResponse> registrar(@Valid @RequestBody UsuarioRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(gestionService.registrar(request));
    }

    @PutMapping("/{id}")
    public UsuarioResponse actualizar(@PathVariable Integer id, @Valid @RequestBody UsuarioRequest request) {
        UsuarioActual bibliotecario = usuarioActual.obtener();
        return Reintentos.alInterbloquear(() -> gestionService.actualizar(id, request, bibliotecario.usuCodigo()));
    }

    // P4: contraseña temporal (solo BIBLIOTECARIO, ver SecurityConfig). Se devuelve una sola vez.
    @PostMapping("/{id}/restablecer-password")
    public RestablecerPasswordResponse restablecerPassword(@PathVariable Integer id) {
        UsuarioActual bibliotecario = usuarioActual.obtener();
        return gestionService.restablecerPassword(id, bibliotecario.usuCodigo());
    }

    @PatchMapping("/{id}/estado")
    public UsuarioResponse cambiarEstado(@PathVariable Integer id, @Valid @RequestBody EstadoRequest request) {
        UsuarioActual bibliotecario = usuarioActual.obtener();
        return Reintentos.alInterbloquear(() -> gestionService.cambiarEstado(id, request.activo(), bibliotecario.usuCodigo()));
    }
}
