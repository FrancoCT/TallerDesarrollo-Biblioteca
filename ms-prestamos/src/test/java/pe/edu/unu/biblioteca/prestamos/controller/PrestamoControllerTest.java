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
import pe.edu.unu.biblioteca.prestamos.dto.AtencionResponse;
import pe.edu.unu.biblioteca.prestamos.dto.LectorDto;
import pe.edu.unu.biblioteca.prestamos.dto.MisPrestamosResponse;
import pe.edu.unu.biblioteca.prestamos.dto.PrestamoResponse;
import pe.edu.unu.biblioteca.prestamos.dto.RecojoResponse;
import pe.edu.unu.biblioteca.prestamos.dto.SolicitudResponse;
import pe.edu.unu.biblioteca.prestamos.exception.GlobalExceptionHandler;
import pe.edu.unu.biblioteca.prestamos.exception.ReglaNegocioException;
import pe.edu.unu.biblioteca.prestamos.security.UsuarioActualProvider;
import pe.edu.unu.biblioteca.prestamos.service.ConsultaService;
import pe.edu.unu.biblioteca.prestamos.service.PrestamoService;
import pe.edu.unu.biblioteca.prestamos.support.ContextoSeguridad;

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

    static final String JSON_ISBN = "{\"isbn\":\"9780201633610\"}";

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

    // ---------- Solicitar (lector) ----------

    @Test
    void elLectorSolicitaYRecibe201ConElCodigoDeRecojo() throws Exception {   // CP-18
        when(prestamoService.solicitar(3, "9780201633610")).thenReturn(new SolicitudResponse(5, "R-000005", 3,
                "Design Patterns", "EST-02-A", LocalDateTime.of(2026, 10, 10, 10, 0),
                LocalDateTime.of(2026, 10, 12, 10, 0), "SOLICITADO"));

        ContextoSeguridad.autenticar(3, "DOCENTE");
        mvc.perform(post("/api/prestamos").contentType(MediaType.APPLICATION_JSON).content(JSON_ISBN))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.codigoRecojo").value("R-000005"))
                .andExpect(jsonPath("$.estado").value("SOLICITADO"));
    }

    @Test
    void elBibliotecarioNoSolicita() throws Exception {   // ya no existe el préstamo directo en mostrador
        ContextoSeguridad.autenticar(1, "BIBLIOTECARIO");
        mvc.perform(post("/api/prestamos").contentType(MediaType.APPLICATION_JSON).content(JSON_ISBN))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("SOLO_LECTOR"));
        verifyNoInteractions(prestamoService);
    }

    @Test
    void sinUsuarioAutenticadoDevuelve401() throws Exception {
        mvc.perform(post("/api/prestamos").contentType(MediaType.APPLICATION_JSON).content(JSON_ISBN))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
    }

    @Test
    void isbnInvalidoDevuelve400ConElCampo() throws Exception {   // RNF03 + RNF04
        ContextoSeguridad.autenticar(3, "DOCENTE");
        mvc.perform(post("/api/prestamos").contentType(MediaType.APPLICATION_JSON).content("{\"isbn\":\"97802\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.campos[0].campo").value("isbn"));
        verifyNoInteractions(prestamoService);
    }

    @Test
    void reglaIncumplidaDevuelve409() throws Exception {
        when(prestamoService.solicitar(any(), any()))
                .thenThrow(new ReglaNegocioException("RN01", "El lector alcanzó el máximo de 3 préstamos simultáneos"));

        ContextoSeguridad.autenticar(2, "ALUMNO");
        mvc.perform(post("/api/prestamos").contentType(MediaType.APPLICATION_JSON).content(JSON_ISBN))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.codigo").value("RN01"));
    }

    @Test
    void cancelarDevuelve204() throws Exception {
        ContextoSeguridad.autenticar(3, "DOCENTE");
        mvc.perform(patch("/api/prestamos/5/cancelar"))
                .andExpect(status().isNoContent());
        verify(prestamoService).cancelar(5, 3);
    }

    // ---------- Recojo y entrega (bibliotecario) ----------

    @Test
    void buscarConCodigoMalFormadoDevuelve400() throws Exception {
        ContextoSeguridad.autenticar(1, "BIBLIOTECARIO");
        mvc.perform(get("/api/prestamos/recojo/ABC"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("CODIGO_RECOJO_INVALIDO"));
        verifyNoInteractions(prestamoService);
    }

    @Test
    void elLectorNoBuscaPorCodigoDeRecojo() throws Exception {
        ContextoSeguridad.autenticar(2, "ALUMNO");
        mvc.perform(get("/api/prestamos/recojo/R-000001"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(prestamoService);
    }

    @Test
    void buscarPorCodigoDevuelveLosDatosDelLector() throws Exception {
        when(prestamoService.buscarPorCodigoRecojo("R-000001")).thenReturn(new RecojoResponse(1, "R-000001",
                "SOLICITADO", LocalDateTime.of(2026, 10, 12, 10, 0), true, 2, "Ana", "Ríos", "2021000002",
                "70000002", 6, "Domain-Driven Design", "EST-03-B"));

        ContextoSeguridad.autenticar(1, "BIBLIOTECARIO");
        mvc.perform(get("/api/prestamos/recojo/R-000001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dni").value("70000002"))
                .andExpect(jsonPath("$.vigente").value(true));
    }

    @Test
    void entregaCorrectaDevuelve200() throws Exception {   // CP-21
        when(prestamoService.entregar(100, "70000002", 1)).thenReturn(comprobante());

        ContextoSeguridad.autenticar(1, "BIBLIOTECARIO");
        mvc.perform(post("/api/prestamos/100/entrega")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"documento\":\"70000002\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("ACTIVO"));
    }

    @Test
    void entregaConDocumentoQueNoCoincideDevuelve409() throws Exception {   // CP-20
        when(prestamoService.entregar(eq(1), eq("12345678"), eq(1)))
                .thenThrow(new ReglaNegocioException("RN10", "El documento presentado no coincide con el lector de la solicitud"));

        ContextoSeguridad.autenticar(1, "BIBLIOTECARIO");
        mvc.perform(post("/api/prestamos/1/entrega")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"documento\":\"12345678\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("RN10"));
    }

    @Test
    void documentoConFormatoInvalidoDevuelve400() throws Exception {
        ContextoSeguridad.autenticar(1, "BIBLIOTECARIO");
        mvc.perform(post("/api/prestamos/1/entrega")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"documento\":\"1234567\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(prestamoService);
    }

    @Test
    void devolucionDevuelve200() throws Exception {
        when(prestamoService.registrarDevolucion(100)).thenReturn(comprobante());

        ContextoSeguridad.autenticar(1, "BIBLIOTECARIO");
        mvc.perform(put("/api/prestamos/100/devolucion"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preCodigo").value(100));
    }

    // ---------- Consultas ----------

    @Test
    void elLectorConsultaSusPropiosPrestamos() throws Exception {
        when(consultaService.misPrestamos(2)).thenReturn(new MisPrestamosResponse(2, "Ana Ríos", "ALUMNO",
                1, 1, 3, 0, null, List.of(), List.of()));

        ContextoSeguridad.autenticar(2, "ALUMNO");
        mvc.perform(get("/api/prestamos/usuario/2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.limite").value(3))
                .andExpect(jsonPath("$.solicitudesPendientes").value(1));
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
    void elBibliotecarioAtiendeAlLectorPorSuCodigo() throws Exception {
        LectorDto ana = new LectorDto(2, "2021000002", "70000002", "Ana", "Ríos", "ana@gmail.com", "ALUMNO", true);
        when(consultaService.atencion("2021000002")).thenReturn(new AtencionResponse(ana,
                new MisPrestamosResponse(2, "Ana Ríos", "ALUMNO", 1, 0, 3, 0, null, List.of(), List.of())));

        ContextoSeguridad.autenticar(1, "BIBLIOTECARIO");
        mvc.perform(get("/api/prestamos/lector/2021000002"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lector.codigoUniversitario").value("2021000002"))
                .andExpect(jsonPath("$.lector.estado").value(true))
                .andExpect(jsonPath("$.situacion.prestamosActivos").value(1));
    }

    @Test
    void elLectorNoUsaElMostrador() throws Exception {
        ContextoSeguridad.autenticar(2, "ALUMNO");
        mvc.perform(get("/api/prestamos/lector/2021000002")).andExpect(status().isForbidden());
        verifyNoInteractions(consultaService);
    }

    @Test
    void vencidosDevuelve200() throws Exception {
        when(consultaService.vencidos()).thenReturn(List.of());

        ContextoSeguridad.autenticar(1, "BIBLIOTECARIO");
        mvc.perform(get("/api/prestamos/vencidos")).andExpect(status().isOk());
    }

    @Test
    void reporteSinFechasDevuelve400() throws Exception {
        ContextoSeguridad.autenticar(1, "BIBLIOTECARIO");
        mvc.perform(get("/api/prestamos/reportes/mas-prestados"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("PARAMETRO_INVALIDO"));
    }

    @Test
    void reporteConFechasDevuelve200() throws Exception {
        when(consultaService.masPrestados(LocalDate.of(2026, 8, 1), LocalDate.of(2026, 10, 31))).thenReturn(List.of());

        ContextoSeguridad.autenticar(1, "BIBLIOTECARIO");
        mvc.perform(get("/api/prestamos/reportes/mas-prestados?desde=2026-08-01&hasta=2026-10-31"))
                .andExpect(status().isOk());
    }
}
