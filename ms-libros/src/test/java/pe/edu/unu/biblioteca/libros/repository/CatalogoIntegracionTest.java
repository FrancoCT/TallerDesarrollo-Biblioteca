package pe.edu.unu.biblioteca.libros.repository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import pe.edu.unu.biblioteca.libros.dto.LibroCatalogoResponse;
import pe.edu.unu.biblioteca.libros.dto.PaginaResponse;
import pe.edu.unu.biblioteca.libros.service.CatalogoService;

import static org.assertj.core.api.Assertions.assertThat;

// CU-02 contra la BD de Docker (02_datos_prueba.sql). Solo lecturas.
@SpringBootTest
class CatalogoIntegracionTest {

    @Autowired CatalogoService catalogoService;

    @Test
    void buscaPorTituloSinDistinguirMayusculas() {
        PaginaResponse<LibroCatalogoResponse> r = catalogoService.buscar("clean", null, 0);

        assertThat(r.totalElementos()).isEqualTo(2);
        assertThat(r.contenido()).extracting(LibroCatalogoResponse::titulo)
                .containsExactly("Clean Code", "The Clean Coder");   // ordenados por título
        assertThat(r.contenido().get(0).disponibles()).isEqualTo("1 de 3");
        assertThat(r.contenido().get(0).ubicacion()).isEqualTo("EST-01-B");
        assertThat(r.contenido().get(0).categoria()).isEqualTo("Programación");
    }

    @Test
    void ignoraLasTildes() {
        PaginaResponse<LibroCatalogoResponse> r = catalogoService.buscar("ingenieria", null, 0);

        assertThat(r.totalElementos()).isEqualTo(1);
        assertThat(r.contenido().get(0).libCodigo()).isEqualTo(1);
    }

    @Test
    void buscaPorAutorYPorIsbn() {
        assertThat(catalogoService.buscar("Fowler", null, 0).contenido())
                .extracting(LibroCatalogoResponse::libCodigo).containsExactly(8);
        assertThat(catalogoService.buscar("9780321125217", null, 0).contenido())
                .extracting(LibroCatalogoResponse::libCodigo).containsExactly(6);
    }

    @Test
    void noMuestraLibrosDadosDeBaja() {   // libro 7: Introduction to Algorithms, estado 0
        assertThat(catalogoService.buscar("Algorithms", null, 0).totalElementos()).isZero();
        assertThat(catalogoService.buscar(null, null, 0).contenido())
                .extracting(LibroCatalogoResponse::libCodigo).doesNotContain(7);
    }

    @Test
    void filtraPorCategoria() {   // categoría 2 Programación: Clean Code, Effective Java, Refactoring
        PaginaResponse<LibroCatalogoResponse> r = catalogoService.buscar(null, 2, 0);

        assertThat(r.totalElementos()).isEqualTo(3);
        assertThat(r.contenido()).extracting(LibroCatalogoResponse::libCodigo).containsExactlyInAnyOrder(2, 4, 8);
    }

    @Test
    void primeraPaginaDeDiezConLosSieteActivos() {
        PaginaResponse<LibroCatalogoResponse> r = catalogoService.buscar(null, null, 0);

        assertThat(r.pagina()).isZero();
        assertThat(r.tamanio()).isEqualTo(10);
        assertThat(r.totalElementos()).isEqualTo(7);
        assertThat(r.totalPaginas()).isEqualTo(1);
        assertThat(r.contenido()).hasSize(7);
    }
}
