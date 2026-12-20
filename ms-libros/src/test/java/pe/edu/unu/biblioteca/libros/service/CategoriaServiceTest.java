package pe.edu.unu.biblioteca.libros.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import pe.edu.unu.biblioteca.libros.dto.CategoriaRequest;
import pe.edu.unu.biblioteca.libros.dto.CategoriaResponse;
import pe.edu.unu.biblioteca.libros.entity.Categoria;
import pe.edu.unu.biblioteca.libros.exception.ApiException;
import pe.edu.unu.biblioteca.libros.exception.DatoInvalidoException;
import pe.edu.unu.biblioteca.libros.exception.RecursoNoEncontradoException;
import pe.edu.unu.biblioteca.libros.exception.ReglaNegocioException;
import pe.edu.unu.biblioteca.libros.repository.CategoriaRepository;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CategoriaServiceTest {

    @Mock CategoriaRepository categoriaRepository;
    @InjectMocks CategoriaService categoriaService;

    private Categoria categoria(int id, String nombre, boolean activa) {
        Categoria c = new Categoria();
        c.setCodigo(id);
        c.setNombre(nombre);
        c.setEstado(activa);
        return c;
    }

    private void esperarCodigo(Runnable accion, Class<? extends ApiException> tipo, String codigo) {
        assertThatThrownBy(accion::run).isInstanceOf(tipo)
                .extracting(e -> ((ApiException) e).getCodigo()).isEqualTo(codigo);
    }

    @Test
    void listaSoloActivasOTodas() {
        when(categoriaRepository.findByEstadoTrueOrderByNombreAsc())
                .thenReturn(List.of(categoria(4, "Algoritmos", true)));
        when(categoriaRepository.findAllByOrderByNombreAsc())
                .thenReturn(List.of(categoria(4, "Algoritmos", true), categoria(5, "Redes", false)));

        assertThat(categoriaService.listar(true)).extracting(CategoriaResponse::nombre).containsExactly("Algoritmos");
        assertThat(categoriaService.listar(false)).hasSize(2);
    }

    @Test
    void registraNormalizadaYActiva() {
        when(categoriaRepository.existsByNombre("Sistemas Operativos")).thenReturn(false);
        when(categoriaRepository.saveAndFlush(any(Categoria.class))).thenAnswer(i -> i.getArgument(0));

        CategoriaResponse r = categoriaService.registrar(new CategoriaRequest("  Sistemas    Operativos ", " "));

        assertThat(r.nombre()).isEqualTo("Sistemas Operativos");
        assertThat(r.descripcion()).isNull();
        assertThat(r.estado()).isTrue();
    }

    @Test
    void categoriaDuplicadaDevuelve409() {
        when(categoriaRepository.existsByNombre("PROGRAMACION")).thenReturn(true);

        esperarCodigo(() -> categoriaService.registrar(new CategoriaRequest("PROGRAMACION", null)),
                ReglaNegocioException.class, "CATEGORIA_DUPLICADA");
        verify(categoriaRepository, never()).saveAndFlush(any());
    }

    @Test
    void categoriaRegistradaALaVezDevuelve409() {
        when(categoriaRepository.existsByNombre("Bases de Datos")).thenReturn(false);
        when(categoriaRepository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("uk_cat_nombre"));

        esperarCodigo(() -> categoriaService.registrar(new CategoriaRequest("Bases de Datos", null)),
                ReglaNegocioException.class, "CATEGORIA_DUPLICADA");
    }

    @Test
    void nombreCortoTrasNormalizarDevuelve400() {   // "  ab   " pasa @Size(min = 3) pero normalizado queda "ab"
        esperarCodigo(() -> categoriaService.registrar(new CategoriaRequest("  ab   ", null)),
                DatoInvalidoException.class, "TEXTO_INVALIDO");
    }

    @Test
    void editarConElNombreDeOtraDevuelve409() {
        when(categoriaRepository.findById(4)).thenReturn(Optional.of(categoria(4, "Algoritmos", true)));
        when(categoriaRepository.existsByNombreAndCodigoNot("Programación", 4)).thenReturn(true);

        esperarCodigo(() -> categoriaService.actualizar(4, new CategoriaRequest("Programación", null)),
                ReglaNegocioException.class, "CATEGORIA_DUPLICADA");
    }

    @Test
    void editarConservandoSuPropioNombre() {
        when(categoriaRepository.findById(4)).thenReturn(Optional.of(categoria(4, "Algoritmos", true)));
        when(categoriaRepository.existsByNombreAndCodigoNot("ALGORITMOS", 4)).thenReturn(false);
        when(categoriaRepository.saveAndFlush(any(Categoria.class))).thenAnswer(i -> i.getArgument(0));

        CategoriaResponse r = categoriaService.actualizar(4, new CategoriaRequest("ALGORITMOS", "Estructuras de datos"));

        assertThat(r.nombre()).isEqualTo("ALGORITMOS");
        assertThat(r.descripcion()).isEqualTo("Estructuras de datos");
    }

    @Test
    void editarInexistenteDevuelve404() {
        when(categoriaRepository.findById(99)).thenReturn(Optional.empty());

        esperarCodigo(() -> categoriaService.actualizar(99, new CategoriaRequest("Algoritmos", null)),
                RecursoNoEncontradoException.class, "CATEGORIA_NO_ENCONTRADA");
    }

    @Test
    void activaYDesactiva() {
        Categoria redes = categoria(5, "Redes", false);
        when(categoriaRepository.findById(5)).thenReturn(Optional.of(redes));

        assertThat(categoriaService.cambiarEstado(5, true).estado()).isTrue();
        assertThat(categoriaService.cambiarEstado(5, false).estado()).isFalse();
    }
}
