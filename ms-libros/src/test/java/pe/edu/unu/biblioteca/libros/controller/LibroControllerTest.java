package pe.edu.unu.biblioteca.libros.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import pe.edu.unu.biblioteca.libros.dto.LibroResponse;
import pe.edu.unu.biblioteca.libros.exception.GlobalExceptionHandler;
import pe.edu.unu.biblioteca.libros.exception.ReglaNegocioException;
import pe.edu.unu.biblioteca.libros.service.CatalogoService;
import pe.edu.unu.biblioteca.libros.service.LibroGestionService;
import pe.edu.unu.biblioteca.libros.service.LibroService;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class LibroControllerTest {

    @Mock LibroService libroService;
    @Mock CatalogoService catalogoService;
    @Mock LibroGestionService libroGestionService;

    MockMvc mvc;

    private final LibroResponse libro1 = new LibroResponse(1, "9786071503145", "Ingeniería del software",
            "Roger S. Pressman", "EST-01-A", 3, 1, true);

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new LibroController(libroService, catalogoService, libroGestionService))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @Test
    void porIsbnDevuelveLosOchoCamposDelContrato() throws Exception {
        when(libroService.obtenerPorIsbn("9786071503145")).thenReturn(libro1);

        mvc.perform(get("/api/libros/isbn/9786071503145"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(8))
                .andExpect(jsonPath("$.libCodigo").value(1))
                .andExpect(jsonPath("$.isbn").value("9786071503145"))
                .andExpect(jsonPath("$.titulo").value("Ingeniería del software"))
                .andExpect(jsonPath("$.autor").value("Roger S. Pressman"))
                .andExpect(jsonPath("$.ubicacion").value("EST-01-A"))
                .andExpect(jsonPath("$.stockTotal").value(3))
                .andExpect(jsonPath("$.stockDisponible").value(1))
                .andExpect(jsonPath("$.estado").value(true));
    }

    @Test
    void porIdDevuelve200() throws Exception {
        when(libroService.obtenerPorId(1)).thenReturn(libro1);

        mvc.perform(get("/api/libros/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.libCodigo").value(1));
    }

    @Test
    void actualizaStock() throws Exception {
        when(libroService.actualizarStock(1, "DESCONTAR"))
                .thenReturn(new LibroResponse(1, "9786071503145", "Ingeniería del software",
                        "Roger S. Pressman", "EST-01-A", 3, 0, true));

        mvc.perform(patch("/api/libros/1/stock")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"operacion\":\"DESCONTAR\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stockDisponible").value(0));
    }

    @Test
    void operacionInvalidaDevuelve400Validacion() throws Exception {
        mvc.perform(patch("/api/libros/1/stock")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"operacion\":\"QUITAR\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.campos[0].campo").value("operacion"));
        verify(libroService, never()).actualizarStock(anyInt(), anyString());
    }

    @Test
    void sinStockPropaga409Rn03() throws Exception {
        when(libroService.actualizarStock(6, "DESCONTAR")).thenThrow(new ReglaNegocioException("RN03",
                "Libro no disponible: no tiene ejemplares disponibles o está dado de baja"));

        mvc.perform(patch("/api/libros/6/stock")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"operacion\":\"DESCONTAR\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.codigo").value("RN03"))
                .andExpect(jsonPath("$.campos").isArray());
    }
}
