package pe.edu.unu.biblioteca.prestamos.gateway;

import feign.FeignException;
import feign.RetryableException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import pe.edu.unu.biblioteca.prestamos.client.LibroClient;
import pe.edu.unu.biblioteca.prestamos.client.dto.LibroDto;
import pe.edu.unu.biblioteca.prestamos.client.dto.StockRequest;
import pe.edu.unu.biblioteca.prestamos.exception.AccesoDenegadoException;
import pe.edu.unu.biblioteca.prestamos.exception.RecursoNoEncontradoException;
import pe.edu.unu.biblioteca.prestamos.exception.ReglaNegocioException;
import pe.edu.unu.biblioteca.prestamos.exception.ServicioNoDisponibleException;

import java.util.function.Supplier;

// Acceso a ms-libros con traducción de errores (RNF07, RN03)
@Component
@RequiredArgsConstructor
public class LibroGateway {

    private static final String NO_DISPONIBLE = "Servicio no disponible, intente nuevamente (el servicio de libros no responde)";
    private final LibroClient libroClient;

    public LibroDto obtenerPorIsbn(String isbn) {
        return consultar(() -> libroClient.obtenerPorIsbn(isbn), "No existe un libro con el ISBN " + isbn);
    }

    public LibroDto obtenerPorId(Integer libCodigo) {
        return consultar(() -> libroClient.obtenerPorId(libCodigo), "No existe el libro " + libCodigo);
    }

    private LibroDto consultar(Supplier<LibroDto> llamada, String mensajeNoEncontrado) {
        try {
            return llamada.get();
        } catch (FeignException.NotFound e) {
            throw new RecursoNoEncontradoException("LIBRO_NO_ENCONTRADO", mensajeNoEncontrado);
        } catch (RetryableException e) {
            throw new ServicioNoDisponibleException(NO_DISPONIBLE);
        } catch (FeignException.Unauthorized | FeignException.Forbidden e) {
            throw new AccesoDenegadoException("ACCESO_DENEGADO_SERVICIO",
                    "El servicio de libros rechazó la solicitud por permisos");
        } catch (FeignException e) {
            throw new ServicioNoDisponibleException(NO_DISPONIBLE);
        }
    }

    // RN03: descuenta 1 unidad; ms-libros responde 409 si ya no hay stock (CP-13)
    public void descontarStock(Integer libCodigo) {
        actualizar(libCodigo, StockRequest.descontar());
    }

    // Repone 1 unidad (devolución, cancelación, vencimiento de reserva o compensación)
    public void reponerStock(Integer libCodigo) {
        actualizar(libCodigo, StockRequest.reponer());
    }

    private void actualizar(Integer libCodigo, StockRequest request) {
        try {
            libroClient.actualizarStock(libCodigo, request);
        } catch (FeignException.Conflict e) {
            throw new ReglaNegocioException("RN03", "Libro no disponible: otra operación tomó el último ejemplar");
        } catch (FeignException.NotFound e) {
            throw new RecursoNoEncontradoException("LIBRO_NO_ENCONTRADO", "No existe el libro " + libCodigo);
        } catch (RetryableException e) {
            throw new ServicioNoDisponibleException(NO_DISPONIBLE);
        } catch (FeignException.Unauthorized | FeignException.Forbidden e) {
            throw new AccesoDenegadoException("ACCESO_DENEGADO_SERVICIO",
                    "El servicio de libros rechazó la solicitud por permisos");
        } catch (FeignException e) {
            throw new ServicioNoDisponibleException(NO_DISPONIBLE);
        }
    }
}
