package pe.edu.unu.biblioteca.libros.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import pe.edu.unu.biblioteca.libros.dto.LibroCatalogoResponse;
import pe.edu.unu.biblioteca.libros.dto.PaginaResponse;
import pe.edu.unu.biblioteca.libros.entity.Categoria;
import pe.edu.unu.biblioteca.libros.entity.Libro;
import pe.edu.unu.biblioteca.libros.exception.ApiException;
import pe.edu.unu.biblioteca.libros.exception.DatoInvalidoException;
import pe.edu.unu.biblioteca.libros.repository.LibroRepository;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CatalogoServiceTest {

    @Mock LibroRepository libroRepository;
    @InjectMocks CatalogoService catalogoService;

    private final PageRequest primeraPagina = PageRequest.of(0, 10, Sort.by("titulo"));

    private Libro cleanCode() {
        Categoria c = new Categoria();
        c.setCodigo(2);
        c.setNombre("Programación");
        Libro l = new Libro();
        l.setCodigo(2);
        l.setCategoria(c);
        l.setIsbn("9780132350884");
        l.setTitulo("Clean Code");
        l.setAutor("Robert C. Martin");
        l.setAnio((short) 2008);
        l.setStockTotal((short) 3);
        l.setStockDisponible((short) 1);
        l.setUbicacion("EST-01-B");
        l.setEstado(true);
        return l;
    }

    @Test
    void textoDeDosCaracteresDevuelve400() {
        assertThatThrownBy(() -> catalogoService.buscar("  cl ", null, 0))
                .isInstanceOf(DatoInvalidoException.class)
                .hasMessage("Ingrese al menos 3 caracteres")
                .extracting(e -> ((ApiException) e).getCodigo()).isEqualTo("TEXTO_MUY_CORTO");
        verifyNoInteractions(libroRepository);
    }

    @Test
    void paginaNegativaDevuelve400() {
        assertThatThrownBy(() -> catalogoService.buscar("clean", null, -1))
                .isInstanceOf(DatoInvalidoException.class)
                .extracting(e -> ((ApiException) e).getCodigo()).isEqualTo("PARAMETRO_INVALIDO");
    }

    @Test
    void normalizaElTextoYPaginaDeDiezPorTitulo() {
        when(libroRepository.buscarCatalogo("clean code", 2, primeraPagina))
                .thenReturn(new PageImpl<>(List.of(cleanCode()), primeraPagina, 1));

        PaginaResponse<LibroCatalogoResponse> r = catalogoService.buscar("  clean    code ", 2, 0);

        assertThat(r.totalElementos()).isEqualTo(1);
        assertThat(r.pagina()).isZero();
        assertThat(r.tamanio()).isEqualTo(10);
        assertThat(r.totalPaginas()).isEqualTo(1);
        LibroCatalogoResponse libro = r.contenido().get(0);
        assertThat(libro.disponibles()).isEqualTo("1 de 3");
        assertThat(libro.ubicacion()).isEqualTo("EST-01-B");
        assertThat(libro.categoria()).isEqualTo("Programación");
    }

    @Test
    void sinTextoListaTodosLosActivos() {
        when(libroRepository.buscarCatalogo(isNull(), isNull(), eq(primeraPagina)))
                .thenReturn(new PageImpl<>(List.of(), primeraPagina, 0));

        assertThat(catalogoService.buscar(null, null, 0).contenido()).isEmpty();
        assertThat(catalogoService.buscar("   ", null, 0).totalElementos()).isZero();
        verify(libroRepository, times(2)).buscarCatalogo(isNull(), isNull(), eq(primeraPagina));
    }
}
