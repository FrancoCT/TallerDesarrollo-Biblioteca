package pe.edu.unu.biblioteca.prestamos.libro;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.unu.biblioteca.prestamos.entity.EstadoPrestamo;
import pe.edu.unu.biblioteca.prestamos.entity.LibroCopia;
import pe.edu.unu.biblioteca.prestamos.event.EventoEjemplares;
import pe.edu.unu.biblioteca.prestamos.exception.RecursoNoEncontradoException;
import pe.edu.unu.biblioteca.prestamos.exception.ReglaNegocioException;
import pe.edu.unu.biblioteca.prestamos.repository.LibroCopiaRepository;
import pe.edu.unu.biblioteca.prestamos.repository.PrestamoRepository;

import java.time.Clock;
import java.time.LocalDateTime;

// Reemplaza al antiguo cliente Feign de ms-libros (rediseño, fase 5):
//  - los datos del libro se leen de la copia local, que mantienen los eventos libro.*
//  - el stock ya no se descuenta en ms-libros: ms-prestamos cuenta sus préstamos en curso y
//    le avisa a ms-libros con el evento ejemplares.actualizados (para mostrar "1 de 3" en el catálogo)
@Slf4j
@Service
@RequiredArgsConstructor
public class LibroCopiaService {

    private final LibroCopiaRepository repositorio;
    private final PrestamoRepository prestamos;
    private final ApplicationEventPublisher eventos;
    private final Clock clock;

    @Transactional(readOnly = true)
    public LibroCopia obtenerPorId(Integer libCodigo) {
        return repositorio.findById(libCodigo)
                .orElseThrow(() -> new RecursoNoEncontradoException("LIBRO_NO_ENCONTRADO", "No existe el libro " + libCodigo));
    }

    // RN03: bloquea el libro (FOR UPDATE) y comprueba que esté activo y tenga un ejemplar libre.
    // Debe llamarse dentro de la transacción de la solicitud: el bloqueo dura hasta el commit.
    @Transactional(propagation = Propagation.MANDATORY)
    public LibroCopia apartar(String isbn) {
        LibroCopia libro = repositorio.findByIsbnParaApartar(isbn)
                .orElseThrow(() -> new RecursoNoEncontradoException("LIBRO_NO_ENCONTRADO", "No existe un libro con el ISBN " + isbn));
        if (!Boolean.TRUE.equals(libro.getActivo())) {
            throw new ReglaNegocioException("RN03", "Libro no disponible: está dado de baja");
        }
        if (disponibles(libro) <= 0) {
            throw new ReglaNegocioException("RN03", "No hay ejemplares disponibles para solicitar");
        }
        return libro;
    }

    // disponibles = total - (solicitudes por recoger + préstamos activos); nunca negativo
    public long disponibles(LibroCopia libro) {
        return Math.max(0, libro.getStockTotal() - enUso(libro.getLibCodigo()));
    }

    // Tras cambiar un préstamo (solicitar, cancelar, expirar, devolver): avisa a ms-libros el nuevo número en uso.
    // Va por el outbox, dentro de la misma transacción: si la operación se deshace, el aviso tampoco sale.
    public void avisarCambio(Integer libCodigo) {
        eventos.publishEvent(EventoEjemplares.de(libCodigo, enUso(libCodigo), LocalDateTime.now(clock)));
    }

    // Evento de ms-libros: trae el estado completo, así que reemplaza la copia (si no es más viejo que ella)
    @Transactional
    public void aplicar(LibroEventoRecibido e) {
        LibroCopia l = repositorio.findById(e.libCodigo()).orElse(null);
        if (l != null && e.fecha().isBefore(l.getActualizado())) {
            log.info("Evento {} del libro {} ignorado: es anterior a la copia local", e.tipo(), e.libCodigo());
            return;
        }
        if (l == null) {
            l = new LibroCopia();
            l.setLibCodigo(e.libCodigo());
        }
        l.setIsbn(e.isbn());
        l.setTitulo(e.titulo());
        l.setAutor(e.autor());
        l.setUbicacion(e.ubicacion());
        l.setStockTotal(e.stockTotal().shortValue());
        l.setActivo(e.activo());
        l.setActualizado(e.fecha());
        repositorio.save(l);
        log.info("Copia local del libro {} actualizada por {}", e.libCodigo(), e.tipo());
    }

    private long enUso(Integer libCodigo) {
        return prestamos.countByLibCodigoAndEstadoIn(libCodigo, EstadoPrestamo.EN_CURSO);
    }
}
