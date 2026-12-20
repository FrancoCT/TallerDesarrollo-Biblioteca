package pe.edu.unu.biblioteca.usuarios.service;

import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.unu.biblioteca.usuarios.dto.UsuarioResponse;
import pe.edu.unu.biblioteca.usuarios.entity.TipoUsuario;
import pe.edu.unu.biblioteca.usuarios.entity.Usuario;
import pe.edu.unu.biblioteca.usuarios.event.UsuarioEvento;
import pe.edu.unu.biblioteca.usuarios.exception.RecursoNoEncontradoException;
import pe.edu.unu.biblioteca.usuarios.exception.ReglaNegocioException;
import pe.edu.unu.biblioteca.usuarios.repository.UsuarioRepository;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

// Lo que le queda al bibliotecario sobre las cuentas: buscarlas y activarlas o desactivarlas.
// Crear la cuenta, editar los datos (vienen del padrón) y recuperar la contraseña son autoservicio (CuentaService).
@Service
@RequiredArgsConstructor
public class GestionUsuarioService {

    static final String ULTIMO_BIBLIOTECARIO = "Debe quedar al menos un bibliotecario activo";

    private final UsuarioRepository usuarioRepository;
    private final ApplicationEventPublisher eventos;
    private final Clock clock;

    // CU-05: listar / buscar
    @Transactional(readOnly = true)
    public List<UsuarioResponse> listar(TipoUsuario tipo, String q) {
        String texto = (q == null || q.isBlank()) ? null : q.trim();
        return usuarioRepository.buscar(tipo, texto).stream().map(UsuarioResponse::de).toList();
    }

    // CU-05: activar / desactivar. Rediseño: ya NO se consulta a ms-prestamos (RN08). Desactivar solo cierra
    // la cuenta; ms-prestamos recibe usuario.desactivado y bloquea nuevos préstamos y reservas (RN05), pero
    // sigue controlando los préstamos que el lector tenga pendientes. Cada servicio aplica sus propias reglas.
    @Transactional
    public UsuarioResponse cambiarEstado(Integer id, boolean activo, Integer usuCodigoBibliotecario) {
        Usuario u = usuarioRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("USUARIO_NO_ENCONTRADO", "No existe el usuario " + id));
        if (!activo) {
            if (id.equals(usuCodigoBibliotecario)) {
                throw new ReglaNegocioException("NO_PUEDE_DESACTIVARSE", "No puede desactivar su propia cuenta");
            }
            if (u.getTipo() == TipoUsuario.BIBLIOTECARIO && Boolean.TRUE.equals(u.getEstado())) {
                validarQueQuedeOtroBibliotecario(id);
            }
        }
        u.setEstado(activo);
        u = usuarioRepository.save(u);
        // Se envía a RabbitMQ solo si la transacción hace commit (PublicadorUsuarios, AFTER_COMMIT)
        eventos.publishEvent(UsuarioEvento.de(activo ? UsuarioEvento.Tipo.USUARIO_ACTUALIZADO
                : UsuarioEvento.Tipo.USUARIO_DESACTIVADO, u, LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS)));
        return UsuarioResponse.de(u);
    }

    // P4: nunca quedarse sin bibliotecario activo. La consulta bloquea las filas (FOR UPDATE), así que dos
    // bibliotecarios que se desactivan uno al otro a la vez no pueden dejar el sistema con 0.
    private void validarQueQuedeOtroBibliotecario(Integer id) {
        boolean quedaOtro = usuarioRepository.findByTipoAndEstado(TipoUsuario.BIBLIOTECARIO, true).stream()
                .anyMatch(b -> !b.getCodigo().equals(id));
        if (!quedaOtro) {
            throw new ReglaNegocioException("ULTIMO_BIBLIOTECARIO", ULTIMO_BIBLIOTECARIO);
        }
    }
}
