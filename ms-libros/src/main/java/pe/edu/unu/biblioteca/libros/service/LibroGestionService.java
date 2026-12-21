package pe.edu.unu.biblioteca.libros.service;

import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.unu.biblioteca.libros.dto.LibroCatalogoResponse;
import pe.edu.unu.biblioteca.libros.dto.LibroRequest;
import pe.edu.unu.biblioteca.libros.entity.Categoria;
import pe.edu.unu.biblioteca.libros.entity.Libro;
import pe.edu.unu.biblioteca.libros.event.LibroEvento;
import pe.edu.unu.biblioteca.libros.exception.DatoInvalidoException;
import pe.edu.unu.biblioteca.libros.exception.RecursoNoEncontradoException;
import pe.edu.unu.biblioteca.libros.exception.ReglaNegocioException;
import pe.edu.unu.biblioteca.libros.repository.CategoriaRepository;
import pe.edu.unu.biblioteca.libros.repository.LibroRepository;
import pe.edu.unu.biblioteca.libros.validation.IsbnUtil;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.Year;
import java.util.Objects;

// CU-04 / RF03: registrar, editar y dar de baja libros (RN08).
// Cada cambio se publica como evento libro.* para que ms-prestamos actualice su copia (fase 5).
@Service
@RequiredArgsConstructor
public class LibroGestionService {

    private static final String UBICACION = "^[A-Z0-9-]{3,20}$";

    private final LibroRepository libroRepository;
    private final CategoriaRepository categoriaRepository;
    private final Clock clock;
    private final ApplicationEventPublisher eventos;

    @Transactional
    public LibroCatalogoResponse registrar(LibroRequest r) {
        String isbn = validarIsbn(r.isbn());
        if (libroRepository.existsByIsbn(isbn)) {
            throw isbnDuplicado(isbn);
        }
        Categoria categoria = categoriaActiva(r.catCodigo());

        Libro libro = new Libro();
        libro.setIsbn(isbn);
        libro.setCategoria(categoria);
        copiarDatos(libro, r);
        // Registro: activo y con todos los ejemplares disponibles
        libro.setStockTotal(r.stockTotal().shortValue());
        libro.setEnUso((short) 0);
        libro.recalcularDisponibles();
        libro.setEstado(true);
        Libro guardado = guardar(libro, isbn);
        publicar(guardado, LibroEvento.REGISTRADO);
        return LibroCatalogoResponse.de(guardado);
    }

    @Transactional
    public LibroCatalogoResponse actualizar(Integer id, LibroRequest r) {
        String isbn = validarIsbn(r.isbn());
        Libro libro = bloquear(id);
        if (libroRepository.existsByIsbnAndCodigoNot(isbn, id)) {
            throw isbnDuplicado(isbn);
        }
        // Una categoría inactiva no admite libros nuevos; si el libro ya estaba en ella, se mantiene
        if (!Objects.equals(libro.getCategoria().getCodigo(), r.catCodigo())) {
            libro.setCategoria(categoriaActiva(r.catCodigo()));
        }

        // RN08: los ejemplares en uso (solicitados o prestados, según ms-prestamos) no pueden quedar fuera del total
        int prestados = libro.getEnUso();
        int nuevoTotal = r.stockTotal();
        if (nuevoTotal < prestados) {
            throw new ReglaNegocioException("RN08", "No se puede reducir el stock total por debajo de los "
                    + prestados + " ejemplar(es) prestado(s) o reservado(s)");
        }
        libro.setIsbn(isbn);
        copiarDatos(libro, r);
        libro.setStockTotal((short) nuevoTotal);
        libro.recalcularDisponibles();
        Libro guardado = guardar(libro, isbn);
        publicar(guardado, LibroEvento.ACTUALIZADO);
        return LibroCatalogoResponse.de(guardado);
    }

    @Transactional
    public LibroCatalogoResponse cambiarEstado(Integer id, boolean activo) {
        Libro libro = bloquear(id);
        if (!activo) {
            // RN08: no se da de baja un libro con ejemplares prestados o reservados
            int prestados = libro.getEnUso();
            if (prestados > 0) {
                throw new ReglaNegocioException("RN08", "No se puede dar de baja: tiene "
                        + prestados + " ejemplar(es) prestado(s) o reservado(s)");
            }
        }
        libro.setEstado(activo);
        publicar(libro, LibroEvento.ACTUALIZADO);
        return LibroCatalogoResponse.de(libro);
    }

    // Se envía después del commit (PublicadorLibros): si la transacción se deshace, no sale nada
    private void publicar(Libro libro, String tipo) {
        eventos.publishEvent(LibroEvento.de(libro, tipo, LocalDateTime.now(clock)));
    }

    // Bloqueo pesimista: un préstamo simultáneo (UPDATE condicional) espera a que termine esta transacción
    private Libro bloquear(Integer id) {
        return libroRepository.findByIdParaActualizar(id).orElseThrow(() ->
                new RecursoNoEncontradoException("LIBRO_NO_ENCONTRADO", "No existe el libro con código " + id));
    }

    // RNF03 (segunda capa): el mismo control que @IsbnValido
    private String validarIsbn(String valor) {
        String isbn = valor == null ? null : valor.strip();
        if (!IsbnUtil.esValido(isbn)) {
            throw new DatoInvalidoException("ISBN_INVALIDO", "ISBN inválido");
        }
        return isbn;
    }

    private Categoria categoriaActiva(Integer catCodigo) {
        Categoria categoria = categoriaRepository.findById(catCodigo).orElseThrow(() ->
                new RecursoNoEncontradoException("CATEGORIA_NO_ENCONTRADA", "No existe la categoría con código " + catCodigo));
        if (!Boolean.TRUE.equals(categoria.getEstado())) {
            throw new ReglaNegocioException("CATEGORIA_INACTIVA",
                    "La categoría " + categoria.getNombre() + " está inactiva y no admite libros nuevos");
        }
        return categoria;
    }

    private void copiarDatos(Libro libro, LibroRequest r) {
        int anioActual = Year.now(clock).getValue();
        if (r.anio() < 1900 || r.anio() > anioActual) {
            throw new DatoInvalidoException("ANIO_INVALIDO", "El año debe estar entre 1900 y " + anioActual);
        }
        String ubicacion = Textos.opcional(r.ubicacion(), "ubicación", 20);
        if (ubicacion != null && !ubicacion.matches(UBICACION)) {
            throw new DatoInvalidoException("UBICACION_INVALIDA",
                    "La ubicación debe tener de 3 a 20 caracteres en mayúsculas, dígitos o guiones (ej. EST-04-B)");
        }
        libro.setTitulo(Textos.requerido(r.titulo(), "título", 1, 150));
        libro.setAutor(Textos.requerido(r.autor(), "autor", 1, 100));
        libro.setEditorial(Textos.opcional(r.editorial(), "editorial", 80));
        libro.setAnio(r.anio().shortValue());
        libro.setUbicacion(ubicacion);
    }

    // saveAndFlush: si otra petición registró el mismo ISBN a la vez, el índice único responde 409 y no 500
    private Libro guardar(Libro libro, String isbn) {
        try {
            return libroRepository.saveAndFlush(libro);
        } catch (DataIntegrityViolationException e) {
            throw isbnDuplicado(isbn);
        }
    }

    private ReglaNegocioException isbnDuplicado(String isbn) {
        return new ReglaNegocioException("ISBN_DUPLICADO", "Ya existe un libro con el ISBN " + isbn);
    }
}
