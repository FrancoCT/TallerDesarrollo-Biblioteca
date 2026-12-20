package pe.edu.unu.biblioteca.libros.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.unu.biblioteca.libros.dto.LibroResponse;
import pe.edu.unu.biblioteca.libros.entity.Libro;
import pe.edu.unu.biblioteca.libros.exception.DatoInvalidoException;
import pe.edu.unu.biblioteca.libros.exception.RecursoNoEncontradoException;
import pe.edu.unu.biblioteca.libros.exception.ReglaNegocioException;
import pe.edu.unu.biblioteca.libros.repository.LibroRepository;

@Slf4j
@Service
@RequiredArgsConstructor
public class LibroService {

    private final LibroRepository libroRepository;

    // Contrato con ms-prestamos: GET /api/libros/{id}
    @Transactional(readOnly = true)
    public LibroResponse obtenerPorId(Integer id) {
        return LibroResponse.de(buscar(id));
    }

    // Contrato con ms-prestamos: GET /api/libros/isbn/{isbn}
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

    // RN03 / CP-13: el stock cambia solo con el UPDATE condicional (una sentencia atómica)
    @Transactional
    public LibroResponse actualizarStock(Integer id, String operacion) {
        if (!libroRepository.existsById(id)) {
            throw noEncontrado(id);
        }
        switch (operacion) {
            case "DESCONTAR" -> {
                if (libroRepository.descontarUno(id) == 0) {
                    throw new ReglaNegocioException("RN03",
                            "Libro no disponible: no tiene ejemplares disponibles o está dado de baja");
                }
            }
            case "REPONER" -> {
                // Idempotente: una devolución nunca queda bloqueada por un descuadre de stock
                if (libroRepository.reponerUno(id) == 0) {
                    log.warn("Reposición ignorada del libro {}: stock ya completo", id);
                }
            }
            default -> throw new DatoInvalidoException("OPERACION_INVALIDA",
                    "La operación debe ser DESCONTAR o REPONER");
        }
        // Se vuelve a leer: el UPDATE limpió el contexto de persistencia
        return LibroResponse.de(buscar(id));
    }

    private Libro buscar(Integer id) {
        return libroRepository.findById(id).orElseThrow(() -> noEncontrado(id));
    }

    private RecursoNoEncontradoException noEncontrado(Integer id) {
        return new RecursoNoEncontradoException("LIBRO_NO_ENCONTRADO", "No existe el libro con código " + id);
    }
}
