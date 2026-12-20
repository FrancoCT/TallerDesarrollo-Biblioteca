package pe.edu.unu.biblioteca.libros.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import pe.edu.unu.biblioteca.libros.dto.CategoriaRequest;
import pe.edu.unu.biblioteca.libros.dto.CategoriaResponse;
import pe.edu.unu.biblioteca.libros.exception.GlobalExceptionHandler;
import pe.edu.unu.biblioteca.libros.exception.ReglaNegocioException;
import pe.edu.unu.biblioteca.libros.service.CategoriaService;

import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class CategoriaControllerTest {

    @Mock CategoriaService categoriaService;

    MockMvc mvc;

    private final CategoriaResponse so = new CategoriaResponse(6, "Sistemas Operativos", null, true);

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new CategoriaController(categoriaService))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @Test
    void listaSoloActivas() throws Exception {
        when(categoriaService.listar(true)).thenReturn(List.of(so));

        mvc.perform(get("/api/categorias").param("soloActivas", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].catCodigo").value(6))
                .andExpect(jsonPath("$[0].estado").value(true));
    }

    @Test
    void sinParametroListaTodas() throws Exception {
        when(categoriaService.listar(false)).thenReturn(List.of());

        mvc.perform(get("/api/categorias")).andExpect(status().isOk());
        verify(categoriaService).listar(false);
    }

    @Test
    void registraYDevuelve201() throws Exception {
        when(categoriaService.registrar(any(CategoriaRequest.class))).thenReturn(so);

        mvc.perform(post("/api/categorias").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"Sistemas Operativos\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nombre").value("Sistemas Operativos"));
    }

    @Test
    void nombreDeDosCaracteresDevuelve400() throws Exception {
        mvc.perform(post("/api/categorias").contentType(MediaType.APPLICATION_JSON).content("{\"nombre\":\"SO\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos[0].campo").value("nombre"));
        verifyNoInteractions(categoriaService);
    }

    @Test
    void duplicadaPropaga409() throws Exception {
        when(categoriaService.actualizar(eq(4), any(CategoriaRequest.class)))
                .thenThrow(new ReglaNegocioException("CATEGORIA_DUPLICADA", "Ya existe la categoría PROGRAMACION"));

        mvc.perform(put("/api/categorias/4").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"PROGRAMACION\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("CATEGORIA_DUPLICADA"));
    }

    @Test
    void cambiaEstado() throws Exception {
        when(categoriaService.cambiarEstado(5, true)).thenReturn(new CategoriaResponse(5, "Redes", null, true));

        mvc.perform(patch("/api/categorias/5/estado").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"activo\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value(true));
    }
}
