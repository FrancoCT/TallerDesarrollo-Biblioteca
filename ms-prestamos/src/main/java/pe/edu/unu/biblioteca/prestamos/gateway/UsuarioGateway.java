package pe.edu.unu.biblioteca.prestamos.gateway;

import feign.FeignException;
import feign.RetryableException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import pe.edu.unu.biblioteca.prestamos.client.UsuarioClient;
import pe.edu.unu.biblioteca.prestamos.client.dto.UsuarioDto;
import pe.edu.unu.biblioteca.prestamos.exception.AccesoDenegadoException;
import pe.edu.unu.biblioteca.prestamos.exception.RecursoNoEncontradoException;
import pe.edu.unu.biblioteca.prestamos.exception.ServicioNoDisponibleException;

import java.util.function.Supplier;

// Acceso a ms-usuarios con traducción de errores (RNF07)
@Component
@RequiredArgsConstructor
public class UsuarioGateway {

    private static final String NO_DISPONIBLE = "Servicio no disponible, intente nuevamente (el servicio de usuarios no responde)";
    private final UsuarioClient usuarioClient;

    public UsuarioDto obtenerPorCodigo(String codigoUniversitario) {
        return ejecutar(() -> usuarioClient.obtenerPorCodigo(codigoUniversitario),
                "No existe un usuario con el código " + codigoUniversitario);
    }

    public UsuarioDto obtenerPorId(Integer usuCodigo) {
        return ejecutar(() -> usuarioClient.obtenerPorId(usuCodigo),
                "No existe el usuario " + usuCodigo);
    }

    private UsuarioDto ejecutar(Supplier<UsuarioDto> llamada, String mensajeNoEncontrado) {
        try {
            return llamada.get();
        } catch (FeignException.NotFound e) {
            throw new RecursoNoEncontradoException("USUARIO_NO_ENCONTRADO", mensajeNoEncontrado);
        } catch (RetryableException e) {           // conexión rechazada o timeout
            throw new ServicioNoDisponibleException(NO_DISPONIBLE);
        } catch (FeignException.Unauthorized | FeignException.Forbidden e) {
            throw new AccesoDenegadoException("ACCESO_DENEGADO_SERVICIO",
                    "El servicio de usuarios rechazó la solicitud por permisos");
        } catch (FeignException e) {               // 5xx u otro fallo del servicio
            throw new ServicioNoDisponibleException(NO_DISPONIBLE);
        }
    }
}
