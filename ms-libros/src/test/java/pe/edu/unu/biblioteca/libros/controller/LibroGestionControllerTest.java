package pe.edu.unu.biblioteca.libros.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import pe.edu.unu.biblioteca.libros.dto.LibroCatalogoResponse;
import pe.edu.unu.biblioteca.libros.dto.LibroRequest;
import pe.edu.unu.biblioteca.libros.dto.PaginaResponse;
import pe.edu.unu.biblioteca.libros.exception.DatoInvalidoException;
import pe.edu.unu.biblioteca.libros.exception.GlobalExceptionHandler;
import pe.edu.unu.biblioteca.libros.exception.ReglaNegocioException;
import pe.edu.unu.biblioteca.libros.service.CatalogoService;
import pe.edu.unu.biblioteca.libros.service.LibroGestionService;
import pe.edu.unu.biblioteca.libros.service.LibroService;

import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Catálogo y gestión de libros (CU-02, CU-04): validación de la primera capa y formato de respuesta
@ExtendWith(MockitoExtension.class)
class LibroGestionControllerTest {

    @Mock LibroService libroService;
    @Mock CatalogoService catalogoService;
    @Mock LibroGestionService libroGestionService;

    MockMvc mvc;

    private final LibroCatalogoResponse nuevo = new LibroCatalogoResponse(9, "9780596009205", "Head First Java",
            "Kathy Sierra", null, 2005, 1, "Ingeniería de Software", "EST-05-A", 2, 2, "2 de 2", true);

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new LibroController(libroService, catalogoService, libroGestionService))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    private String cuerpo(String isbn, int stockTotal, String ubicacion) {
        return "{\"isbn\":\"" + isbn + "\",\"titulo\":\"Head First Java\",\"autor\":\"Kathy Sierra\","
                + "\"anio\":2005,\"catCodigo\":1,\"stockTotal\":" + stockTotal
                + (ubicacion == null ? "" : ",\"ubicacion\":\"" + ubicacion + "\"") + "}";
    }

    @Test
    void registraYDevuelve201() throws Exception {
        when(libroGestionService.registrar(any(LibroRequest.class))).thenReturn(nuevo);

        mvc.perform(post("/api/libros").contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo("9780596009205", 2, "EST-05-A")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.libCodigo").value(9))
                .andExpect(jsonPath("$.disponibles").value("2 de 2"));
    }

    @Test
    void isbnInvalidoDevuelve400ConElCampoIsbn() throws Exception {   // CP-08, primera capa
        mvc.perform(post("/api/libros").contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo("9786071503146", 1, null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.campos.length()").value(1))
                .andExpect(jsonPath("$.campos[0].campo").value("isbn"))
                .andExpect(jsonPath("$.campos[0].mensaje").value("ISBN inválido"));
        verifyNoInteractions(libroGestionService);
    }

    @Test
    void stockCeroDevuelve400() throws Exception {
        mvc.perform(post("/api/libros").contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo("9780596009205", 0, null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos[0].campo").value("stockTotal"));
    }

    @Test
    void stockMilDevuelve400() throws Exception {
        mvc.perform(put("/api/libros/1").contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo("9780596009205", 1000, null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos[0].campo").value("stockTotal"));
        verifyNoInteractions(libroGestionService);
    }

    @Test
    void ubicacionEnMinusculasDevuelve400() throws Exception {
        mvc.perform(post("/api/libros").contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo("9780596009205", 1, "est-01-a")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos[0].campo").value("ubicacion"));
    }

    @Test
    void catalogoPaginadoConTotalElementos() throws Exception {
        when(catalogoService.buscar("clean", null, 0))
                .thenReturn(new PaginaResponse<>(List.of(nuevo), 0, 10, 1, 1));

        mvc.perform(get("/api/libros").param("q", "clean"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(1))
                .andExpect(jsonPath("$.pagina").value(0))
                .andExpect(jsonPath("$.tamanio").value(10))
                .andExpect(jsonPath("$.totalPaginas").value(1))
                .andExpect(jsonPath("$.contenido[0].disponibles").value("2 de 2"));
    }

    @Test
    void textoCortoDevuelve400() throws Exception {
        when(catalogoService.buscar("cl", 2, 1))
                .thenThrow(new DatoInvalidoException("TEXTO_MUY_CORTO", "Ingrese al menos 3 caracteres"));

        mvc.perform(get("/api/libros").param("q", "cl").param("categoria", "2").param("page", "1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("TEXTO_MUY_CORTO"));
    }

    @Test
    void actualizaYDevuelve200() throws Exception {
        when(libroGestionService.actualizar(eq(9), any(LibroRequest.class))).thenReturn(nuevo);

        mvc.perform(put("/api/libros/9").contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo("9780596009205", 2, null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isbn").value("9780596009205"));
    }

    @Test
    void bajaConPrestadosPropaga409Rn08() throws Exception {
        when(libroGestionService.cambiarEstado(1, false)).thenThrow(new ReglaNegocioException("RN08",
                "No se puede dar de baja: tiene 2 ejemplar(es) prestado(s) o reservado(s)"));

        mvc.perform(patch("/api/libros/1/estado").contentType(MediaType.APPLICATION_JSON).content("{\"activo\":false}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("RN08"));
    }

    @Test
    void estadoSinValorDevuelve400() throws Exception {
        mvc.perform(patch("/api/libros/1/estado").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos[0].campo").value("activo"));
    }
}
