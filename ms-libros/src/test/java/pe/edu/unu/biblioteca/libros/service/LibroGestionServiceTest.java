package pe.edu.unu.biblioteca.libros.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import pe.edu.unu.biblioteca.libros.dto.LibroCatalogoResponse;
import pe.edu.unu.biblioteca.libros.dto.LibroRequest;
import pe.edu.unu.biblioteca.libros.entity.Categoria;
import pe.edu.unu.biblioteca.libros.entity.Libro;
import pe.edu.unu.biblioteca.libros.event.LibroEvento;
import pe.edu.unu.biblioteca.libros.exception.ApiException;
import pe.edu.unu.biblioteca.libros.exception.DatoInvalidoException;
import pe.edu.unu.biblioteca.libros.exception.RecursoNoEncontradoException;
import pe.edu.unu.biblioteca.libros.exception.ReglaNegocioException;
import pe.edu.unu.biblioteca.libros.repository.CategoriaRepository;
import pe.edu.unu.biblioteca.libros.repository.LibroRepository;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LibroGestionServiceTest {

    @Mock LibroRepository libroRepository;
    @Mock CategoriaRepository categoriaRepository;
    @Mock ApplicationEventPublisher eventos;

    LibroGestionService servicio;

    // 15/06/2026 en Lima: el año máximo permitido es 2026
    final Clock clock = Clock.fixed(Instant.parse("2026-06-15T15:00:00Z"), ZoneId.of("America/Lima"));

    @BeforeEach
    void setUp() {
        servicio = new LibroGestionService(libroRepository, categoriaRepository, clock, eventos);
    }

    private Categoria categoria(int id, boolean activa) {
        Categoria c = new Categoria();
        c.setCodigo(id);
        c.setNombre(activa ? "Ingeniería de Software" : "Redes");
        c.setEstado(activa);
        return c;
    }

    private LibroRequest request(String isbn, int anio, int catCodigo, int stockTotal) {
        return new LibroRequest(isbn, "  Head   First Java ", "Kathy Sierra", "  ", anio, catCodigo, stockTotal, "EST-05-A");
    }

    // Libro 3: 3 de total con 2 en uso (dato que llega de ms-prestamos) -> 1 disponible
    private Libro libroConPrestados() {
        Libro l = new Libro();
        l.setCodigo(3);
        l.setCategoria(categoria(1, true));
        l.setIsbn("9780201633610");
        l.setTitulo("Design Patterns");
        l.setAutor("Gamma");
        l.setAnio((short) 1994);
        l.setStockTotal((short) 3);
        l.setEnUso((short) 2);
        l.setStockDisponible((short) 1);
        l.setEstado(true);
        return l;
    }

    private void guardarDevuelveElMismo() {
        when(libroRepository.saveAndFlush(any(Libro.class))).thenAnswer(i -> i.getArgument(0));
    }

    private LibroEvento eventoPublicado() {
        ArgumentCaptor<LibroEvento> c = ArgumentCaptor.forClass(LibroEvento.class);
        verify(eventos).publishEvent(c.capture());
        return c.getValue();
    }

    private void esperarCodigo(Runnable accion, Class<? extends ApiException> tipo, String codigo) {
        assertThatThrownBy(accion::run).isInstanceOf(tipo)
                .extracting(e -> ((ApiException) e).getCodigo()).isEqualTo(codigo);
    }

    // ---------- Registro ----------

    @Test
    void registraActivoConDisponibleIgualAlTotal() {
        when(libroRepository.existsByIsbn("9780596009205")).thenReturn(false);
        when(categoriaRepository.findById(1)).thenReturn(Optional.of(categoria(1, true)));
        guardarDevuelveElMismo();

        LibroCatalogoResponse r = servicio.registrar(request("9780596009205", 2026, 1, 4));

        assertThat(r.stockTotal()).isEqualTo(4);
        assertThat(r.stockDisponible()).isEqualTo(4);
        assertThat(r.disponibles()).isEqualTo("4 de 4");
        assertThat(r.estado()).isTrue();
        assertThat(r.titulo()).isEqualTo("Head First Java");   // normalizado
        assertThat(r.editorial()).isNull();                     // solo espacios -> null
        assertThat(r.anio()).isEqualTo(2026);

        LibroEvento e = eventoPublicado();   // ms-prestamos se entera del libro nuevo
        assertThat(e.tipo()).isEqualTo(LibroEvento.REGISTRADO);
        assertThat(e.routingKey()).isEqualTo("libro.registrado");
        assertThat(e.isbn()).isEqualTo("9780596009205");
        assertThat(e.stockTotal()).isEqualTo(4);
        assertThat(e.activo()).isTrue();
    }

    @Test
    void isbnConDigitoVerificadorIncorrectoDevuelve400() {   // CP-08
        assertThatThrownBy(() -> servicio.registrar(request("9786071503146", 2020, 1, 1)))
                .isInstanceOf(DatoInvalidoException.class)
                .hasMessage("ISBN inválido")
                .extracting(e -> ((ApiException) e).getCodigo()).isEqualTo("ISBN_INVALIDO");
        verifyNoInteractions(categoriaRepository);
        verify(libroRepository, never()).saveAndFlush(any());
    }

    @Test
    void anioFuturoDevuelve400() {
        when(libroRepository.existsByIsbn("9780596009205")).thenReturn(false);
        when(categoriaRepository.findById(1)).thenReturn(Optional.of(categoria(1, true)));

        esperarCodigo(() -> servicio.registrar(request("9780596009205", 2027, 1, 1)),
                DatoInvalidoException.class, "ANIO_INVALIDO");
        verify(libroRepository, never()).saveAndFlush(any());
    }

    @Test
    void isbnDuplicadoDevuelve409() {
        when(libroRepository.existsByIsbn("9780132350884")).thenReturn(true);

        esperarCodigo(() -> servicio.registrar(request("9780132350884", 2020, 1, 1)),
                ReglaNegocioException.class, "ISBN_DUPLICADO");
    }

    @Test
    void isbnRegistradoALaVezDevuelve409() {   // el índice único gana la carrera
        when(libroRepository.existsByIsbn("9780596009205")).thenReturn(false);
        when(categoriaRepository.findById(1)).thenReturn(Optional.of(categoria(1, true)));
        when(libroRepository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("uk_lib_isbn"));

        esperarCodigo(() -> servicio.registrar(request("9780596009205", 2020, 1, 1)),
                ReglaNegocioException.class, "ISBN_DUPLICADO");
    }

    @Test
    void categoriaInexistenteDevuelve404() {
        when(libroRepository.existsByIsbn("9780596009205")).thenReturn(false);
        when(categoriaRepository.findById(99)).thenReturn(Optional.empty());

        esperarCodigo(() -> servicio.registrar(request("9780596009205", 2020, 99, 1)),
                RecursoNoEncontradoException.class, "CATEGORIA_NO_ENCONTRADA");
    }

    @Test
    void categoriaInactivaDevuelve409() {
        when(libroRepository.existsByIsbn("9780596009205")).thenReturn(false);
        when(categoriaRepository.findById(5)).thenReturn(Optional.of(categoria(5, false)));

        esperarCodigo(() -> servicio.registrar(request("9780596009205", 2020, 5, 1)),
                ReglaNegocioException.class, "CATEGORIA_INACTIVA");
    }

    @Test
    void ubicacionEnMinusculasDevuelve400() {
        when(libroRepository.existsByIsbn("9780596009205")).thenReturn(false);
        when(categoriaRepository.findById(1)).thenReturn(Optional.of(categoria(1, true)));
        LibroRequest r = new LibroRequest("9780596009205", "Titulo", "Autor", null, 2020, 1, 1, "est-01-a");

        esperarCodigo(() -> servicio.registrar(r), DatoInvalidoException.class, "UBICACION_INVALIDA");
    }

    @Test
    void tituloSoloConEspaciosDevuelve400() {
        when(libroRepository.existsByIsbn("9780596009205")).thenReturn(false);
        when(categoriaRepository.findById(1)).thenReturn(Optional.of(categoria(1, true)));
        LibroRequest r = new LibroRequest("9780596009205", "   ", "Autor", null, 2020, 1, 1, null);

        esperarCodigo(() -> servicio.registrar(r), DatoInvalidoException.class, "TEXTO_INVALIDO");
    }

    // ---------- Edición (RN08) ----------

    @Test
    void reducirElTotalPorDebajoDeLosPrestadosDevuelve409Rn08() {
        when(libroRepository.findByIdParaActualizar(3)).thenReturn(Optional.of(libroConPrestados()));
        when(libroRepository.existsByIsbnAndCodigoNot("9780201633610", 3)).thenReturn(false);

        assertThatThrownBy(() -> servicio.actualizar(3, request("9780201633610", 1994, 1, 1)))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("No se puede reducir el stock total por debajo de los 2 ejemplar(es) prestado(s) o reservado(s)")
                .extracting(e -> ((ApiException) e).getCodigo()).isEqualTo("RN08");
        verify(libroRepository, never()).saveAndFlush(any());
        verifyNoInteractions(eventos);
    }

    @Test
    void aumentarElTotalRecalculaElDisponible() {   // 3 de total, 1 disponible -> total 5 -> disponible 3
        when(libroRepository.findByIdParaActualizar(3)).thenReturn(Optional.of(libroConPrestados()));
        when(libroRepository.existsByIsbnAndCodigoNot("9780201633610", 3)).thenReturn(false);
        guardarDevuelveElMismo();

        LibroCatalogoResponse r = servicio.actualizar(3, request("9780201633610", 1994, 1, 5));

        assertThat(r.stockTotal()).isEqualTo(5);
        assertThat(r.stockDisponible()).isEqualTo(3);
        assertThat(r.disponibles()).isEqualTo("3 de 5");

        LibroEvento e = eventoPublicado();
        assertThat(e.routingKey()).isEqualTo("libro.actualizado");
        assertThat(e.stockTotal()).isEqualTo(5);
    }

    @Test
    void editarConIsbnDeOtroLibroDevuelve409() {
        when(libroRepository.findByIdParaActualizar(3)).thenReturn(Optional.of(libroConPrestados()));
        when(libroRepository.existsByIsbnAndCodigoNot("9780132350884", 3)).thenReturn(true);

        esperarCodigo(() -> servicio.actualizar(3, request("9780132350884", 1994, 1, 3)),
                ReglaNegocioException.class, "ISBN_DUPLICADO");
    }

    @Test
    void editarUnLibroInexistenteDevuelve404() {
        when(libroRepository.findByIdParaActualizar(99)).thenReturn(Optional.empty());

        esperarCodigo(() -> servicio.actualizar(99, request("9780596009205", 2020, 1, 1)),
                RecursoNoEncontradoException.class, "LIBRO_NO_ENCONTRADO");
    }

    @Test
    void moverAUnaCategoriaInactivaDevuelve409() {
        when(libroRepository.findByIdParaActualizar(3)).thenReturn(Optional.of(libroConPrestados()));
        when(libroRepository.existsByIsbnAndCodigoNot("9780201633610", 3)).thenReturn(false);
        when(categoriaRepository.findById(5)).thenReturn(Optional.of(categoria(5, false)));

        esperarCodigo(() -> servicio.actualizar(3, request("9780201633610", 1994, 5, 3)),
                ReglaNegocioException.class, "CATEGORIA_INACTIVA");
    }

    @Test
    void unLibroYaUbicadoEnCategoriaInactivaSeMantieneAlEditar() {
        Libro libro = libroConPrestados();
        libro.setCategoria(categoria(5, false));
        when(libroRepository.findByIdParaActualizar(3)).thenReturn(Optional.of(libro));
        when(libroRepository.existsByIsbnAndCodigoNot("9780201633610", 3)).thenReturn(false);
        guardarDevuelveElMismo();

        assertThat(servicio.actualizar(3, request("9780201633610", 1994, 5, 3)).catCodigo()).isEqualTo(5);
        verifyNoInteractions(categoriaRepository);
    }

    // ---------- Baja (RN08) ----------

    @Test
    void darDeBajaConPrestadosDevuelve409Rn08() {
        Libro libro = libroConPrestados();
        when(libroRepository.findByIdParaActualizar(3)).thenReturn(Optional.of(libro));

        assertThatThrownBy(() -> servicio.cambiarEstado(3, false))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("No se puede dar de baja: tiene 2 ejemplar(es) prestado(s) o reservado(s)");
        assertThat(libro.getEstado()).isTrue();
        verifyNoInteractions(eventos);
    }

    @Test
    void darDeBajaSinPrestadosOk() {
        Libro libro = libroConPrestados();
        libro.setEnUso((short) 0);
        when(libroRepository.findByIdParaActualizar(3)).thenReturn(Optional.of(libro));

        assertThat(servicio.cambiarEstado(3, false).estado()).isFalse();
        assertThat(libro.getEstado()).isFalse();
        LibroEvento e = eventoPublicado();   // ms-prestamos deja de aceptar solicitudes de este libro
        assertThat(e.activo()).isFalse();
        assertThat(e.tipo()).isEqualTo(LibroEvento.ACTUALIZADO);
    }

    @Test
    void reactivarUnLibroDadoDeBaja() {
        Libro libro = libroConPrestados();
        libro.setEstado(false);
        when(libroRepository.findByIdParaActualizar(3)).thenReturn(Optional.of(libro));

        assertThat(servicio.cambiarEstado(3, true).estado()).isTrue();
    }
}
