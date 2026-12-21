package pe.edu.unu.biblioteca.libros.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.unu.biblioteca.libros.dto.LibroResponse;
import pe.edu.unu.biblioteca.libros.entity.Libro;
import pe.edu.unu.biblioteca.libros.exception.DatoInvalidoException;
import pe.edu.unu.biblioteca.libros.exception.RecursoNoEncontradoException;
import pe.edu.unu.biblioteca.libros.repository.LibroRepository;

import java.time.LocalDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class LibroService {

    private final LibroRepository libroRepository;

    // GET /api/libros/{id}
    @Transactional(readOnly = true)
    public LibroResponse obtenerPorId(Integer id) {
        return LibroResponse.de(buscar(id));
    }

    // GET /api/libros/isbn/{isbn}
    @Transactional(readOnly = true)
    public LibroResponse obtenerPorIsbn(String isbn) {
        if (isbn == null || !isbn.matches("\\d{13}")) {
            throw new DatoInvalidoException("ISBN_INVALIDO", "ISBN inválido: debe tener 13 dígitos");
        }
        return libroRepository.findByIsbn(isbn)
                .map(LibroResponse::de)
                .orElseThrow(() -> new RecursoNoEncontradoException("LIBRO_NO_ENCONTRADO",
                        "No existe un libro con ISBN " + isbn));
    }

    // Evento ejemplares.actualizados de ms-prestamos: cuántos ejemplares del libro están en uso.
    // Trae el número ABSOLUTO; uno más viejo que el último aplicado se descarta (pudo llegar tarde).
    @Transactional
    public void aplicarEjemplaresEnUso(Integer libCodigo, int enUso, LocalDateTime fecha) {
        Libro libro = libroRepository.findByIdParaActualizar(libCodigo).orElse(null);
        if (libro == null) {
            log.warn("Evento de ejemplares ignorado: no existe el libro {}", libCodigo);
            return;
        }
        if (libro.getEnUsoActualizado() != null && fecha.isBefore(libro.getEnUsoActualizado())) {
            log.info("Evento de ejemplares del libro {} ignorado: es anterior al último aplicado", libCodigo);
            return;
        }
        libro.setEnUso((short) enUso);
        libro.setEnUsoActualizado(fecha);
        libro.recalcularDisponibles();
        log.info("Libro {}: {} ejemplar(es) en uso, {} disponible(s)", libCodigo, enUso, libro.getStockDisponible());
    }

    private Libro buscar(Integer id) {
        return libroRepository.findById(id).orElseThrow(() -> noEncontrado(id));
    }

    private RecursoNoEncontradoException noEncontrado(Integer id) {
        return new RecursoNoEncontradoException("LIBRO_NO_ENCONTRADO", "No existe el libro con código " + id);
    }
}
