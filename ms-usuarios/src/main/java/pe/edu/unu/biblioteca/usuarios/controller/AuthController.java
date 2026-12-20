package pe.edu.unu.biblioteca.usuarios.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import pe.edu.unu.biblioteca.usuarios.dto.*;
import pe.edu.unu.biblioteca.usuarios.service.AuthService;
import pe.edu.unu.biblioteca.usuarios.service.CuentaService;

// Todo lo de /api/auth es público (SecurityConfig): ingresar, crear la cuenta y recuperar la contraseña
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final CuentaService cuentaService;

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request.correo(), request.password());
    }

    // Paso 1 del registro: valida contra el padrón y envía el código al correo institucional
    @PostMapping("/registro")
    public ResponseEntity<RegistroResponse> registro(@Valid @RequestBody RegistroRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(cuentaService.registrar(request.codigoUniversitario(), request.dni(), request.password()));
    }

    // Paso 2 del registro: con el código la cuenta queda activa y se inicia sesión
    @PostMapping("/verificar")
    public LoginResponse verificar(@Valid @RequestBody VerificacionRequest request) {
        return cuentaService.verificar(request.codigoUniversitario(), request.codigo());
    }

    // Bibliotecario dado de alta por otro bibliotecario: crea su contraseña con el código e inicia sesión
    @PostMapping("/activar")
    public LoginResponse activar(@Valid @RequestBody ActivacionRequest request) {
        return cuentaService.activar(request.codigoUniversitario(), request.codigo(), request.password());
    }

    @PostMapping("/reenviar-codigo")
    public RegistroResponse reenviarCodigo(@Valid @RequestBody ReenvioRequest request) {
        return cuentaService.reenviarCodigo(request.codigoUniversitario());
    }

    // Olvidé mi contraseña: siempre 202 con el mismo mensaje (no revela si el correo tiene cuenta)
    @PostMapping("/recuperar")
    public ResponseEntity<MensajeResponse> recuperar(@Valid @RequestBody RecuperacionRequest request) {
        cuentaService.recuperar(request.correo());
        return ResponseEntity.accepted().body(new MensajeResponse(
                "Si el correo pertenece a una cuenta, te enviamos un código para crear una nueva contraseña"));
    }

    @PostMapping("/restablecer")
    public ResponseEntity<Void> restablecer(@Valid @RequestBody RestablecerRequest request) {
        cuentaService.restablecer(request.correo(), request.codigo(), request.passwordNueva());
        return ResponseEntity.noContent().build();
    }
}
