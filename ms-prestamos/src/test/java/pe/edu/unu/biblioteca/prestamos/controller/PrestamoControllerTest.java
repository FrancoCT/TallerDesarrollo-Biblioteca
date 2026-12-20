package pe.edu.unu.biblioteca.prestamos.controller;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import pe.edu.unu.biblioteca.prestamos.dto.MisPrestamosResponse;
import pe.edu.unu.biblioteca.prestamos.dto.PendientesResponse;
import pe.edu.unu.biblioteca.prestamos.dto.PrestamoResponse;
import pe.edu.unu.biblioteca.prestamos.exception.GlobalExceptionHandler;
import pe.edu.unu.biblioteca.prestamos.exception.ReglaNegocioException;
import pe.edu.unu.biblioteca.prestamos.exception.ServicioNoDisponibleException;
import pe.edu.unu.biblioteca.prestamos.security.UsuarioActualProvider;
import pe.edu.unu.biblioteca.prestamos.service.ConsultaService;
import pe.edu.unu.biblioteca.prestamos.support.ContextoSeguridad;
import pe.edu.unu.biblioteca.prestamos.service.PrestamoService;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class PrestamoControllerTest {

    @Mock PrestamoService prestamoService;
    @Mock ConsultaService consultaService;

    MockMvc mvc;

    static final String JSON_VALIDO = "{\"codigoUniversitario\":\"2021000002\",\"isbn\":\"9786071503145\"}";

    @BeforeEach
    void setUp() {
        PrestamoController controller = new PrestamoController(prestamoService, consultaService, new UsuarioActualProvider());
        mvc = MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @AfterEach
    void limpiar() {
        ContextoSeguridad.limpiar();
    }

    private PrestamoResponse comprobante() {
        return new PrestamoResponse(100, 2, "Ana Ríos", 1, "Ingeniería del software",
                LocalDateTime.of(2026, 10, 10, 10, 0), LocalDate.of(2026, 10, 17), null, 0, "ACTIVO", null);
    }

    @Test
    void registrarPrestamoDevuelve201() throws Exception {
        when(prestamoService.registrarPrestamo("2021000002", "9786071503145", 1)).thenReturn(comprobante());

        ContextoSeguridad.autenticar(1, "BIBLIOTECARIO");
        mvc.perform(post("/api/prestamos")
                        .contentType(MediaType.APPLICATION_JSON).content(JSON_VALIDO))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.preCodigo").value(100))
                .andExpect(jsonPath("$.estado").value("ACTIVO"));
    }

    @Test
    void codigoUniversitarioInvalidoDevuelve400ConElCampo() throws Exception {   // RNF03 + RNF04
        ContextoSeguridad.autenticar(1, "BIBLIOTECARIO");
        mvc.perform(post("/api/prestamos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"codigoUniversitario\":\"123\",\"isbn\":\"9786071503145\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.campos[0].campo").value("codigoUniversitario"));
        verifyNoInteractions(prestamoService);
    }

    @Test
    void sinUsuarioAutenticadoDevuelve401() throws Exception {
        mvc.perform(post("/api/prestamos").contentType(MediaType.APPLICATION_JSON).content(JSON_VALIDO))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
    }

    @Test
    void unAlumnoNoPuedeRegistrarPrestamos() throws Exception {
        ContextoSeguridad.autenticar(2, "ALUMNO");
        mvc.perform(post("/api/prestamos")
                        .contentType(MediaType.APPLICATION_JSON).content(JSON_VALIDO))
                .andExpect(status().isForbidden());
        verifyNoInteractions(prestamoService);
    }

    @Test
    void reglaIncumplidaDevuelve409() throws Exception {
        when(prestamoService.registrarPrestamo(any(), any(), any()))
                .thenThrow(new ReglaNegocioException("RN01", "El lector alcanzó el máximo de 3 préstamos simultáneos"));

        ContextoSeguridad.autenticar(1, "BIBLIOTECARIO");
        mvc.perform(post("/api/prestamos")
                        .contentType(MediaType.APPLICATION_JSON).content(JSON_VALIDO))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.codigo").value("RN01"));
    }

    @Test
    void servicioCaidoDevuelve503() throws Exception {   // CP-12
        when(prestamoService.registrarPrestamo(any(), any(), any()))
                .thenThrow(new ServicioNoDisponibleException("El servicio de libros no está disponible"));

        ContextoSeguridad.autenticar(1, "BIBLIOTECARIO");
        mvc.perform(post("/api/prestamos")
                        .contentType(MediaType.APPLICATION_JSON).content(JSON_VALIDO))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    void devolucionDevuelve200() throws Exception {
        when(prestamoService.registrarDevolucion(100)).thenReturn(comprobante());

        ContextoSeguridad.autenticar(1, "BIBLIOTECARIO");
        mvc.perform(put("/api/prestamos/100/devolucion")
                        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preCodigo").value(100));
    }

    @Test
    void elLectorConsultaSusPropiosPrestamos() throws Exception {
        when(consultaService.misPrestamos(2)).thenReturn(new MisPrestamosResponse(2, "Ana Ríos", "ALUMNO",
                1, 3, 0, 0, null, List.of(), List.of(), List.of()));

        ContextoSeguridad.autenticar(2, "ALUMNO");
        mvc.perform(get("/api/prestamos/usuario/2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.limite").value(3));
    }

    @Test
    void elLectorNoPuedeVerPrestamosAjenos() throws Exception {
        ContextoSeguridad.autenticar(2, "ALUMNO");
        mvc.perform(get("/api/prestamos/usuario/4"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("ACCESO_AJENO"));
        verifyNoInteractions(consultaService);
    }

    @Test
    void vencidosDevuelve200() throws Exception {
        when(consultaService.vencidos()).thenReturn(List.of());

        ContextoSeguridad.autenticar(1, "BIBLIOTECARIO");
        mvc.perform(get("/api/prestamos/vencidos"))
                .andExpect(status().isOk());
    }

    @Test
    void reporteSinFechasDevuelve400() throws Exception {
        ContextoSeguridad.autenticar(1, "BIBLIOTECARIO");
        mvc.perform(get("/api/prestamos/reportes/mas-prestados")
                        )
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("PARAMETRO_INVALIDO"));
    }

    @Test
    void reporteConFechasDevuelve200() throws Exception {
        when(consultaService.masPrestados(LocalDate.of(2026, 8, 1), LocalDate.of(2026, 10, 31))).thenReturn(List.of());

        ContextoSeguridad.autenticar(1, "BIBLIOTECARIO");
        mvc.perform(get("/api/prestamos/reportes/mas-prestados?desde=2026-08-01&hasta=2026-10-31")
                        )
                .andExpect(status().isOk());
    }

    @Test
    void pendientesDevuelve200ParaBibliotecario() throws Exception {   // RN08
        when(consultaService.pendientes(4)).thenReturn(new PendientesResponse(4, 3, 0));

        ContextoSeguridad.autenticar(1, "BIBLIOTECARIO");
        mvc.perform(get("/api/prestamos/usuario/4/pendientes")
                        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.usuCodigo").value(4))
                .andExpect(jsonPath("$.prestamosActivos").value(3))
                .andExpect(jsonPath("$.reservasPendientes").value(0));
    }

    @Test
    void pendientesDa403ParaAlumno() throws Exception {
        ContextoSeguridad.autenticar(2, "ALUMNO");
        mvc.perform(get("/api/prestamos/usuario/4/pendientes")
                        )
                .andExpect(status().isForbidden());
        verifyNoInteractions(consultaService);
    }
}
