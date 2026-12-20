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
import pe.edu.unu.biblioteca.prestamos.dto.PrestamoResponse;
import pe.edu.unu.biblioteca.prestamos.dto.ReservaDetalleResponse;
import pe.edu.unu.biblioteca.prestamos.dto.ReservaResponse;
import pe.edu.unu.biblioteca.prestamos.exception.GlobalExceptionHandler;
import pe.edu.unu.biblioteca.prestamos.exception.ReglaNegocioException;
import pe.edu.unu.biblioteca.prestamos.security.UsuarioActualProvider;
import pe.edu.unu.biblioteca.prestamos.service.ConsultaService;
import pe.edu.unu.biblioteca.prestamos.support.ContextoSeguridad;
import pe.edu.unu.biblioteca.prestamos.service.ReservaService;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class ReservaControllerTest {

    @Mock ReservaService reservaService;
    @Mock ConsultaService consultaService;

    MockMvc mvc;

    @BeforeEach
    void setUp() {
        ReservaController controller = new ReservaController(reservaService, consultaService, new UsuarioActualProvider());
        mvc = MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @AfterEach
    void limpiar() {
        ContextoSeguridad.limpiar();
    }

    @Test
    void elLectorReservaYRecibe201ConElCodigo() throws Exception {   // CP-18
        when(reservaService.reservar(3, "9780201633610")).thenReturn(new ReservaResponse(5, "R-000005", 3,
                "Design Patterns", "EST-02-A", LocalDateTime.of(2026, 10, 10, 10, 0),
                LocalDateTime.of(2026, 10, 12, 10, 0), "PENDIENTE"));

        ContextoSeguridad.autenticar(3, "DOCENTE");
        mvc.perform(post("/api/reservas")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"isbn\":\"9780201633610\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.numero").value("R-000005"));
    }

    @Test
    void elBibliotecarioNoReserva() throws Exception {
        ContextoSeguridad.autenticar(1, "BIBLIOTECARIO");
        mvc.perform(post("/api/reservas")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"isbn\":\"9780201633610\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("SOLO_LECTOR"));
    }

    @Test
    void isbnInvalidoDevuelve400() throws Exception {
        ContextoSeguridad.autenticar(3, "DOCENTE");
        mvc.perform(post("/api/reservas")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"isbn\":\"97802\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos[0].campo").value("isbn"));
    }

    @Test
    void misReservasDevuelve200() throws Exception {
        when(consultaService.misReservas(3)).thenReturn(List.of());

        ContextoSeguridad.autenticar(3, "DOCENTE");
        mvc.perform(get("/api/reservas/mias"))
                .andExpect(status().isOk());
    }

    @Test
    void cancelarDevuelve204() throws Exception {
        ContextoSeguridad.autenticar(3, "DOCENTE");
        mvc.perform(patch("/api/reservas/5/cancelar"))
                .andExpect(status().isNoContent());
        verify(reservaService).cancelar(5, 3);
    }

    @Test
    void buscarConCodigoMalFormadoDevuelve400() throws Exception {
        ContextoSeguridad.autenticar(1, "BIBLIOTECARIO");
        mvc.perform(get("/api/reservas/codigo/ABC"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("CODIGO_RESERVA_INVALIDO"));
        verifyNoInteractions(reservaService);
    }

    @Test
    void buscarReservaDevuelveLosDatosDelLector() throws Exception {
        when(reservaService.buscarPorNumero("R-000001")).thenReturn(new ReservaDetalleResponse(1, "R-000001",
                "PENDIENTE", LocalDateTime.of(2026, 10, 12, 10, 0), true, 2, "Ana", "Ríos", "2021000002",
                "70000002", 6, "Domain-Driven Design", "EST-03-B"));

        ContextoSeguridad.autenticar(1, "BIBLIOTECARIO");
        mvc.perform(get("/api/reservas/codigo/R-000001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dni").value("70000002"))
                .andExpect(jsonPath("$.vigente").value(true));
    }

    @Test
    void entregaCorrectaDevuelve201() throws Exception {   // CP-21
        when(reservaService.registrarEntrega(1, "70000002", 1)).thenReturn(new PrestamoResponse(200, 2, "Ana Ríos", 6,
                "Domain-Driven Design", LocalDateTime.of(2026, 10, 10, 10, 0), LocalDate.of(2026, 10, 17),
                null, 0, "ACTIVO", null));

        ContextoSeguridad.autenticar(1, "BIBLIOTECARIO");
        mvc.perform(post("/api/reservas/1/entrega")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"documento\":\"70000002\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.preCodigo").value(200));
    }

    @Test
    void entregaConDocumentoQueNoCoincideDevuelve409() throws Exception {   // CP-20
        when(reservaService.registrarEntrega(eq(1), eq("12345678"), eq(1)))
                .thenThrow(new ReglaNegocioException("RN10", "El documento presentado no coincide con el lector de la reserva"));

        ContextoSeguridad.autenticar(1, "BIBLIOTECARIO");
        mvc.perform(post("/api/reservas/1/entrega")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"documento\":\"12345678\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("RN10"));
    }

    @Test
    void documentoConFormatoInvalidoDevuelve400() throws Exception {
        ContextoSeguridad.autenticar(1, "BIBLIOTECARIO");
        mvc.perform(post("/api/reservas/1/entrega")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"documento\":\"1234567\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(reservaService);
    }
}
