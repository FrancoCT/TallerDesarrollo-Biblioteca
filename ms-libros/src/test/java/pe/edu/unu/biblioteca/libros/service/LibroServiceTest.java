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
import pe.edu.unu.biblioteca.libros.repository.LibroRepository;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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

    // ---------- ejemplares.actualizados (llega de ms-prestamos) ----------

    final LocalDateTime t0 = LocalDateTime.of(2026, 6, 15, 10, 0);

    @Test
    void aplicaLosEjemplaresEnUsoYRecalculaLosDisponibles() {
        Libro l = libro(5, 3, 3);
        when(libroRepository.findByIdParaActualizar(5)).thenReturn(Optional.of(l));

        libroService.aplicarEjemplaresEnUso(5, 2, t0);

        assertThat(l.getEnUso()).isEqualTo((short) 2);
        assertThat(l.getStockDisponible()).isEqualTo((short) 1);
        assertThat(l.getEnUsoActualizado()).isEqualTo(t0);
    }

    @Test
    void ignoraUnEventoMasViejoQueElUltimoAplicado() {   // llegaron en desorden
        Libro l = libro(5, 3, 1);
        l.setEnUso((short) 2);
        l.setEnUsoActualizado(t0);
        when(libroRepository.findByIdParaActualizar(5)).thenReturn(Optional.of(l));

        libroService.aplicarEjemplaresEnUso(5, 0, t0.minusSeconds(1));

        assertThat(l.getEnUso()).isEqualTo((short) 2);
        assertThat(l.getStockDisponible()).isEqualTo((short) 1);
    }

    @Test
    void elMismoEventoRepetidoNoCambiaNada() {   // es un conteo absoluto, no un +1/-1
        Libro l = libro(5, 3, 3);
        when(libroRepository.findByIdParaActualizar(5)).thenReturn(Optional.of(l));

        libroService.aplicarEjemplaresEnUso(5, 1, t0);
        libroService.aplicarEjemplaresEnUso(5, 1, t0);

        assertThat(l.getStockDisponible()).isEqualTo((short) 2);
    }

    @Test
    void losDisponiblesNoBajanDeCero() {   // el bibliotecario redujo el total mientras había préstamos
        Libro l = libro(6, 1, 1);
        when(libroRepository.findByIdParaActualizar(6)).thenReturn(Optional.of(l));

        libroService.aplicarEjemplaresEnUso(6, 2, t0);

        assertThat(l.getStockDisponible()).isEqualTo((short) 0);
    }

    @Test
    void ignoraUnLibroQueNoExiste() {
        when(libroRepository.findByIdParaActualizar(99)).thenReturn(Optional.empty());

        libroService.aplicarEjemplaresEnUso(99, 1, t0);

        verify(libroRepository).findByIdParaActualizar(99);
        verifyNoMoreInteractions(libroRepository);
    }
}
