package pe.edu.unu.biblioteca.usuarios.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import pe.edu.unu.biblioteca.usuarios.dto.LoginRequest;
import pe.edu.unu.biblioteca.usuarios.dto.LoginResponse;
import pe.edu.unu.biblioteca.usuarios.service.AuthService;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request.correo(), request.password());
    }
}
