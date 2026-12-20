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
import pe.edu.unu.biblioteca.usuarios.service.CuentaService;
import pe.edu.unu.biblioteca.usuarios.service.GestionUsuarioService;
import pe.edu.unu.biblioteca.usuarios.service.Reintentos;
import pe.edu.unu.biblioteca.usuarios.service.UsuarioConsultaService;

import java.util.List;

// Los lectores crean su cuenta solos (/api/auth/registro). Aquí: datos propios, cambio de contraseña y, para
// el bibliotecario, buscar cuentas, activarlas o desactivarlas y dar de alta a otro bibliotecario.
@RestController
@RequestMapping("/api/usuarios")
@RequiredArgsConstructor
public class UsuarioController {

    private final UsuarioConsultaService consultaService;
    private final UsuarioActualProvider usuarioActual;
    private final AuthService authService;
    private final GestionUsuarioService gestionService;
    private final CuentaService cuentaService;

    // Mostrador del portal: el bibliotecario busca al lector por su código universitario
    @GetMapping("/codigo/{codigo}")
    public UsuarioResponse porCodigo(@PathVariable String codigo) {
        return consultaService.obtenerPorCodigo(codigo);
    }

    // El propio usuario o el bibliotecario
    @GetMapping("/{id}")
    public UsuarioResponse porId(@PathVariable Integer id) {
        usuarioActual.requerirPropietarioOBibliotecario(id);
        return consultaService.obtenerPorId(id);
    }

    // Cambio voluntario (o primer ingreso de las cuentas antiguas): solo el propio usuario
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

    // Alta de un bibliotecario del padrón de personal; recibe un código para crear su contraseña (/api/auth/activar)
    @PostMapping("/bibliotecarios")
    public ResponseEntity<RegistroResponse> altaBibliotecario(@Valid @RequestBody AltaBibliotecarioRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(cuentaService.altaBibliotecario(request.codigo()));
    }

    @PatchMapping("/{id}/estado")
    public UsuarioResponse cambiarEstado(@PathVariable Integer id, @Valid @RequestBody EstadoRequest request) {
        UsuarioActual bibliotecario = usuarioActual.obtener();
        return Reintentos.alInterbloquear(() -> gestionService.cambiarEstado(id, request.activo(), bibliotecario.usuCodigo()));
    }
}
