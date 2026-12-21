package pe.edu.unu.biblioteca.prestamos.simulado;

import pe.edu.unu.biblioteca.prestamos.client.LibroClient;
import pe.edu.unu.biblioteca.prestamos.client.dto.LibroDto;
import pe.edu.unu.biblioteca.prestamos.client.dto.StockRequest;

import java.util.LinkedHashMap;
import java.util.Map;

// ms-libros simulado con stock en memoria (ISBN-13 válidos).
// El stock disponible inicial ya descuenta los préstamos activos y solicitudes pendientes de 02_datos_prueba.sql.
public class LibroClientSimulado implements LibroClient {

    private static final class Libro {
        final int libCodigo; final String isbn; final String titulo; final String autor; final String ubicacion;
        final int stockTotal; int stockDisponible;

        Libro(int libCodigo, String isbn, String titulo, String autor, String ubicacion, int total, int disponible) {
            this.libCodigo = libCodigo; this.isbn = isbn; this.titulo = titulo; this.autor = autor;
            this.ubicacion = ubicacion; this.stockTotal = total; this.stockDisponible = disponible;
        }

        LibroDto dto() {
            return new LibroDto(libCodigo, isbn, titulo, autor, ubicacion, stockTotal, stockDisponible, true);
        }
    }

    private final Map<Integer, Libro> libros = new LinkedHashMap<>();

    public LibroClientSimulado() {
        agregar(new Libro(1, "9786071503145", "Ingeniería del software", "Roger Pressman", "EST-01-A", 3, 1));
        agregar(new Libro(2, "9780132350884", "Clean Code", "Robert C. Martin", "EST-01-B", 3, 1));
        agregar(new Libro(3, "9780201633610", "Design Patterns", "Gamma et al.", "EST-02-A", 3, 2));
        agregar(new Libro(4, "9780134685991", "Effective Java", "Joshua Bloch", "EST-02-B", 3, 2));
        agregar(new Libro(5, "9780137081073", "The Clean Coder", "Robert C. Martin", "EST-03-A", 3, 3));
        agregar(new Libro(6, "9780321125217", "Domain-Driven Design", "Eric Evans", "EST-03-B", 2, 0));
    }

    private void agregar(Libro l) {
        libros.put(l.libCodigo, l);
    }

    @Override
    public synchronized LibroDto obtenerPorIsbn(String isbn) {
        return libros.values().stream()
                .filter(l -> l.isbn.equals(isbn))
                .findFirst()
                .map(Libro::dto)
                .orElseThrow(() -> ErroresFeignSimulados.error(404, "Libro no encontrado"));
    }

    @Override
    public synchronized LibroDto obtenerPorId(Integer libCodigo) {
        Libro l = libros.get(libCodigo);
        if (l == null) {
            throw ErroresFeignSimulados.error(404, "Libro no encontrado");
        }
        return l.dto();
    }

    // Igual que el UPDATE condicional real: nunca baja de 0 ni supera el total
    @Override
    public synchronized void actualizarStock(Integer libCodigo, StockRequest request) {
        Libro l = libros.get(libCodigo);
        if (l == null) {
            throw ErroresFeignSimulados.error(404, "Libro no encontrado");
        }
        if ("DESCONTAR".equals(request.operacion())) {
            if (l.stockDisponible <= 0) {
                throw ErroresFeignSimulados.error(409, "Sin stock");
            }
            l.stockDisponible--;
        } else if ("REPONER".equals(request.operacion()) && l.stockDisponible < l.stockTotal) {
            l.stockDisponible++;
        }
    }
}
