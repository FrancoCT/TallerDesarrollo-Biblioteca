package pe.edu.unu.biblioteca.usuarios.controller;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import pe.edu.unu.biblioteca.usuarios.dto.UsuarioCreadoResponse;
import pe.edu.unu.biblioteca.usuarios.dto.UsuarioRequest;
import pe.edu.unu.biblioteca.usuarios.dto.UsuarioResponse;
import pe.edu.unu.biblioteca.usuarios.entity.TipoUsuario;
import pe.edu.unu.biblioteca.usuarios.exception.DatoInvalidoException;
import pe.edu.unu.biblioteca.usuarios.exception.GlobalExceptionHandler;
import pe.edu.unu.biblioteca.usuarios.exception.RecursoNoEncontradoException;
import pe.edu.unu.biblioteca.usuarios.security.UsuarioActualProvider;
import pe.edu.unu.biblioteca.usuarios.service.AuthService;
import pe.edu.unu.biblioteca.usuarios.service.GestionUsuarioService;
import pe.edu.unu.biblioteca.usuarios.service.UsuarioConsultaService;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class UsuarioControllerTest {

    @Mock UsuarioConsultaService consultaService;
    @Mock AuthService authService;
    @Mock GestionUsuarioService gestionService;

    MockMvc mvc;

    static final String JSON_LECTOR = """
            {"codigoUniversitario":"2026000099","dni":"79999999","nombres":"José","apellidos":"Ñañez Peña",
             "correo":"jose@gmail.com","tipo":"ALUMNO"}""";

    @BeforeEach
    void setUp() {
        autenticar("1", "BIBLIOTECARIO");
        UsuarioController controller = new UsuarioController(consultaService, new UsuarioActualProvider(), authService, gestionService);
        mvc = MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    // Simula el usuario que viene en el JWT
    private void autenticar(String usuCodigo, String rol) {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "HS256").subject(usuCodigo).claim("rol", rol).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    private UsuarioResponse ana() {
        return new UsuarioResponse(2, "2021000002", "70000002", "Ana", "Ríos", "ana.rios@gmail.com", "ALUMNO", true);
    }

    @Test
    void porIdDevuelve200SinPassword() throws Exception {
        when(consultaService.obtenerPorId(2)).thenReturn(ana());

        mvc.perform(get("/api/usuarios/2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.usuCodigo").value(2))
                .andExpect(jsonPath("$.dni").value("70000002"))
                .andExpect(jsonPath("$.tipo").value("ALUMNO"))
                .andExpect(jsonPath("$.estado").value(true))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    void alumnoNoPuedeVerDatosDeOtroUsuario() throws Exception {
        autenticar("2", "ALUMNO");

        mvc.perform(get("/api/usuarios/4"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("ACCESO_AJENO"));

        verifyNoInteractions(consultaService);
    }

    @Test
    void porCodigoDevuelve200() throws Exception {
        when(consultaService.obtenerPorCodigo("2021000002")).thenReturn(ana());

        mvc.perform(get("/api/usuarios/codigo/2021000002"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codigoUniversitario").value("2021000002"));
    }

    @Test
    void porIdInexistenteDevuelve404() throws Exception {
        when(consultaService.obtenerPorId(99))
                .thenThrow(new RecursoNoEncontradoException("USUARIO_NO_ENCONTRADO", "No existe el usuario 99"));

        mvc.perform(get("/api/usuarios/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.codigo").value("USUARIO_NO_ENCONTRADO"));
    }

    @Test
    void porCodigoInvalidoDevuelve400() throws Exception {
        when(consultaService.obtenerPorCodigo("123"))
                .thenThrow(new DatoInvalidoException("CODIGO_INVALIDO", "El código universitario debe tener exactamente 10 dígitos"));

        mvc.perform(get("/api/usuarios/codigo/123"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("CODIGO_INVALIDO"));
    }

    // ---------- CU-05: gestión de lectores ----------

    private String jsonCon(String campo, String valor) {
        return JSON_LECTOR.replaceFirst("\"" + campo + "\":\"[^\"]*\"", "\"" + campo + "\":\"" + valor + "\"");
    }

    @Test
    void registrarDevuelve201ConContrasenaInicial() throws Exception {
        UsuarioResponse creado = new UsuarioResponse(9, "2026000099", "79999999", "José", "Ñañez Peña",
                "jose@gmail.com", "ALUMNO", true);
        when(gestionService.registrar(any(UsuarioRequest.class))).thenReturn(new UsuarioCreadoResponse(creado, "abcDEFg234"));

        mvc.perform(post("/api/usuarios").contentType(MediaType.APPLICATION_JSON).content(JSON_LECTOR))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.usuario.usuCodigo").value(9))
                .andExpect(jsonPath("$.usuario.password").doesNotExist())
                .andExpect(jsonPath("$.passwordInicial").value("abcDEFg234"));
    }

    @Test
    void nombresConNumerosDa400() throws Exception {
        mvc.perform(post("/api/usuarios").contentType(MediaType.APPLICATION_JSON).content(jsonCon("nombres", "Ana2")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.campos[0].campo").value("nombres"));

        verifyNoInteractions(gestionService);
    }

    @Test
    void correoInvalidoDa400() throws Exception {
        mvc.perform(post("/api/usuarios").contentType(MediaType.APPLICATION_JSON).content(jsonCon("correo", "no-es-correo")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos[0].campo").value("correo"));

        verifyNoInteractions(gestionService);
    }

    @Test
    void correoSinPuntoEnElDominioDa400() throws Exception {
        mvc.perform(post("/api/usuarios").contentType(MediaType.APPLICATION_JSON).content(jsonCon("correo", "ana@gmail")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos[0].campo").value("correo"))
                .andExpect(jsonPath("$.campos[0].mensaje").value("El correo debe tener un dominio válido (ej. nombre@gmail.com)"));

        verifyNoInteractions(gestionService);
    }

    @Test
    void tipoInexistenteDa400() throws Exception {
        mvc.perform(post("/api/usuarios").contentType(MediaType.APPLICATION_JSON).content(jsonCon("tipo", "ADMIN")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("JSON_INVALIDO"));

        verifyNoInteractions(gestionService);
    }

    @Test
    void listarConFiltrosDevuelve200() throws Exception {
        when(gestionService.listar(TipoUsuario.ALUMNO, "rios")).thenReturn(List.of(ana()));

        mvc.perform(get("/api/usuarios").param("tipo", "ALUMNO").param("q", "rios"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].apellidos").value("Ríos"));
    }

    @Test
    void desactivarDevuelve200() throws Exception {
        UsuarioResponse inactivo = new UsuarioResponse(6, "2021000006", "70000006", "Jorge", "Ruiz",
                "jorge.ruiz@gmail.com", "ALUMNO", false);
        when(gestionService.cambiarEstado(6, false, 1)).thenReturn(inactivo);

        mvc.perform(patch("/api/usuarios/6/estado").contentType(MediaType.APPLICATION_JSON).content("{\"activo\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value(false));
    }
}
