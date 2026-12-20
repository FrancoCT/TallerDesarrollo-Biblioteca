package pe.edu.unu.biblioteca.libros.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pe.edu.unu.biblioteca.libros.dto.LibroResponse;
import pe.edu.unu.biblioteca.libros.entity.Libro;
import pe.edu.unu.biblioteca.libros.exception.ApiException;
import pe.edu.unu.biblioteca.libros.exception.DatoInvalidoException;
import pe.edu.unu.biblioteca.libros.exception.RecursoNoEncontradoException;
import pe.edu.unu.biblioteca.libros.exception.ReglaNegocioException;
import pe.edu.unu.biblioteca.libros.repository.LibroRepository;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LibroServiceTest {

    @Mock LibroRepository libroRepository;
    @InjectMocks LibroService libroService;

    private Libro libro(int id, int total, int disponible) {
        Libro l = new Libro();
        l.setCodigo(id);
        l.setIsbn("9780137081073");
        l.setTitulo("The Clean Coder");
        l.setAutor("Robert C. Martin");
        l.setUbicacion("EST-03-A");
        l.setStockTotal((short) total);
        l.setStockDisponible((short) disponible);
        l.setEstado(true);
        return l;
    }

    @Test
    void obtienePorId() {
        when(libroRepository.findById(5)).thenReturn(Optional.of(libro(5, 3, 3)));

        LibroResponse r = libroService.obtenerPorId(5);

        assertThat(r).isEqualTo(new LibroResponse(5, "9780137081073", "The Clean Coder", "Robert C. Martin",
                "EST-03-A", 3, 3, true));
    }

    @Test
    void idInexistenteDevuelve404() {
        when(libroRepository.findById(99)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> libroService.obtenerPorId(99))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .extracting(e -> ((ApiException) e).getCodigo()).isEqualTo("LIBRO_NO_ENCONTRADO");
    }

    @Test
    void obtienePorIsbn() {
        when(libroRepository.findByIsbn("9780137081073")).thenReturn(Optional.of(libro(5, 3, 3)));

        assertThat(libroService.obtenerPorIsbn("9780137081073").libCodigo()).isEqualTo(5);
    }

    @Test
    void isbnMalFormadoDevuelve400() {
        for (String isbn : new String[] {"978013708107", "97801370810X3", "97801370810733", null}) {
            assertThatThrownBy(() -> libroService.obtenerPorIsbn(isbn))
                    .isInstanceOf(DatoInvalidoException.class)
                    .extracting(e -> ((ApiException) e).getCodigo()).isEqualTo("ISBN_INVALIDO");
        }
        verify(libroRepository, never()).findByIsbn(anyString());
    }

    @Test
    void isbnInexistenteDevuelve404() {
        when(libroRepository.findByIsbn("9780596009205")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> libroService.obtenerPorIsbn("9780596009205"))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .extracting(e -> ((ApiException) e).getCodigo()).isEqualTo("LIBRO_NO_ENCONTRADO");
    }

    @Test
    void actualizarStockDeLibroInexistenteDevuelve404() {
        when(libroRepository.existsById(99)).thenReturn(false);

        assertThatThrownBy(() -> libroService.actualizarStock(99, "DESCONTAR"))
                .isInstanceOf(RecursoNoEncontradoException.class);
        verify(libroRepository, never()).descontarUno(anyInt());
    }

    @Test
    void descontarSinFilasDevuelve409Rn03() {   // RN03: sin stock o dado de baja
        when(libroRepository.existsById(6)).thenReturn(true);
        when(libroRepository.descontarUno(6)).thenReturn(0);

        assertThatThrownBy(() -> libroService.actualizarStock(6, "DESCONTAR"))
                .isInstanceOf(ReglaNegocioException.class)
                .extracting(e -> ((ApiException) e).getCodigo()).isEqualTo("RN03");
    }

    @Test
    void descontarDevuelveElLibroReleido() {
        when(libroRepository.existsById(5)).thenReturn(true);
        when(libroRepository.descontarUno(5)).thenReturn(1);
        when(libroRepository.findById(5)).thenReturn(Optional.of(libro(5, 3, 2)));

        LibroResponse r = libroService.actualizarStock(5, "DESCONTAR");

        assertThat(r.stockDisponible()).isEqualTo(2);
        verify(libroRepository).descontarUno(5);
        verify(libroRepository).findById(5);
    }

    @Test
    void reponerSinFilasNoEsError() {           // idempotente: stock ya completo
        when(libroRepository.existsById(5)).thenReturn(true);
        when(libroRepository.reponerUno(5)).thenReturn(0);
        when(libroRepository.findById(5)).thenReturn(Optional.of(libro(5, 3, 3)));

        LibroResponse r = libroService.actualizarStock(5, "REPONER");

        assertThat(r.stockDisponible()).isEqualTo(3);
    }

    @Test
    void reponerDevuelveElLibroReleido() {
        when(libroRepository.existsById(5)).thenReturn(true);
        when(libroRepository.reponerUno(5)).thenReturn(1);
        when(libroRepository.findById(5)).thenReturn(Optional.of(libro(5, 3, 3)));

        assertThat(libroService.actualizarStock(5, "REPONER").stockDisponible()).isEqualTo(3);
        verify(libroRepository).reponerUno(5);
    }

    @Test
    void operacionDesconocidaDevuelve400() {
        when(libroRepository.existsById(5)).thenReturn(true);

        assertThatThrownBy(() -> libroService.actualizarStock(5, "QUITAR"))
                .isInstanceOf(DatoInvalidoException.class);
        verify(libroRepository, never()).descontarUno(anyInt());
        verify(libroRepository, never()).reponerUno(anyInt());
    }
}
