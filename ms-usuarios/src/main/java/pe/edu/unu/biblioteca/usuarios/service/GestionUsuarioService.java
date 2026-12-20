package pe.edu.unu.biblioteca.usuarios.service;

import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.unu.biblioteca.usuarios.client.dto.PendientesDto;
import pe.edu.unu.biblioteca.usuarios.dto.RestablecerPasswordResponse;
import pe.edu.unu.biblioteca.usuarios.dto.UsuarioCreadoResponse;
import pe.edu.unu.biblioteca.usuarios.dto.UsuarioRequest;
import pe.edu.unu.biblioteca.usuarios.dto.UsuarioResponse;
import pe.edu.unu.biblioteca.usuarios.entity.TipoUsuario;
import pe.edu.unu.biblioteca.usuarios.entity.Usuario;
import pe.edu.unu.biblioteca.usuarios.event.UsuarioEvento;
import pe.edu.unu.biblioteca.usuarios.exception.DatoInvalidoException;
import pe.edu.unu.biblioteca.usuarios.exception.RecursoNoEncontradoException;
import pe.edu.unu.biblioteca.usuarios.exception.ReglaNegocioException;
import pe.edu.unu.biblioteca.usuarios.gateway.PrestamosGateway;
import pe.edu.unu.biblioteca.usuarios.repository.UsuarioRepository;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
@RequiredArgsConstructor
public class GestionUsuarioService {

    static final String NO_SE_PUDO_GUARDAR =
            "No se pudo guardar: el código, el DNI o el correo ya están registrados, o algún dato no cumple el formato";
    static final String ULTIMO_BIBLIOTECARIO = "Debe quedar al menos un bibliotecario activo";

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final GeneradorPassword generadorPassword;
    private final PrestamosGateway prestamosGateway;
    private final ApplicationEventPublisher eventos;
    private final Clock clock;

    // CU-05: listar / buscar
    @Transactional(readOnly = true)
    public List<UsuarioResponse> listar(TipoUsuario tipo, String q) {
        String texto = (q == null || q.isBlank()) ? null : q.trim();
        return usuarioRepository.buscar(tipo, texto).stream().map(UsuarioResponse::de).toList();
    }

    // CU-05: registrar con contraseña inicial
    @Transactional
    public UsuarioCreadoResponse registrar(UsuarioRequest req) {
        DatosNormalizados datos = normalizar(req);
        if (usuarioRepository.existsByCodigoUniversitario(req.codigoUniversitario())) {
            throw new ReglaNegocioException("CODIGO_DUPLICADO", "Código universitario ya registrado");
        }
        if (usuarioRepository.existsByDni(req.dni())) {
            throw new ReglaNegocioException("DNI_DUPLICADO", "DNI ya registrado");
        }
        if (usuarioRepository.existsByCorreo(datos.correo())) {
            throw new ReglaNegocioException("CORREO_DUPLICADO", "Correo ya registrado");
        }
        String passwordInicial = generadorPassword.generar();
        Usuario u = new Usuario();
        copiarDatos(req, datos, u);
        u.setPassword(passwordEncoder.encode(passwordInicial));
        u.setEstado(true);
        u.setDebeCambiarPassword(true);
        u.setIntentosFallidos(0);
        try {
            u = usuarioRepository.saveAndFlush(u);
        } catch (DataIntegrityViolationException e) {   // respaldo: registro simultáneo o CHECK de la BD
            throw new ReglaNegocioException("DATO_DUPLICADO", NO_SE_PUDO_GUARDAR);
        }
        publicar(UsuarioEvento.Tipo.USUARIO_REGISTRADO, u);
        return new UsuarioCreadoResponse(UsuarioResponse.de(u), passwordInicial);
    }

    // CU-05: editar (no cambia contraseña ni estado). P4: el tipo se puede cambiar, con estas reglas:
    // nadie cambia su propio tipo; un bibliotecario deja de serlo solo sin pendientes (RN08) y sin dejar 0 activos
    @Transactional
    public UsuarioResponse actualizar(Integer id, UsuarioRequest req, Integer usuCodigoActual) {
        Usuario u = buscar(id);
        DatosNormalizados datos = normalizar(req);
        if (req.tipo() != u.getTipo()) {
            if (id.equals(usuCodigoActual)) {
                throw new ReglaNegocioException("NO_PUEDE_CAMBIAR_SU_TIPO", "No puede cambiar su propio tipo de usuario");
            }
            if (u.getTipo() == TipoUsuario.BIBLIOTECARIO) {
                validarSinPendientes(id, "No se puede cambiar el tipo");
                if (Boolean.TRUE.equals(u.getEstado())) {
                    validarQueQuedeOtroBibliotecario(id);
                }
            }
        }
        if (usuarioRepository.existsByCodigoUniversitarioAndCodigoNot(req.codigoUniversitario(), id)) {
            throw new ReglaNegocioException("CODIGO_DUPLICADO", "Código universitario ya registrado");
        }
        if (usuarioRepository.existsByDniAndCodigoNot(req.dni(), id)) {
            throw new ReglaNegocioException("DNI_DUPLICADO", "DNI ya registrado");
        }
        if (usuarioRepository.existsByCorreoAndCodigoNot(datos.correo(), id)) {
            throw new ReglaNegocioException("CORREO_DUPLICADO", "Correo ya registrado");
        }
        copiarDatos(req, datos, u);
        try {
            u = usuarioRepository.saveAndFlush(u);
        } catch (DataIntegrityViolationException e) {
            throw new ReglaNegocioException("DATO_DUPLICADO", NO_SE_PUDO_GUARDAR);
        }
        publicar(UsuarioEvento.Tipo.USUARIO_ACTUALIZADO, u);
        return UsuarioResponse.de(u);
    }

    // CU-05: activar / desactivar con RN08
    @Transactional
    public UsuarioResponse cambiarEstado(Integer id, boolean activo, Integer usuCodigoBibliotecario) {
        Usuario u = buscar(id);
        if (!activo) {
            if (id.equals(usuCodigoBibliotecario)) {
                throw new ReglaNegocioException("NO_PUEDE_DESACTIVARSE", "No puede desactivar su propia cuenta");
            }
            if (u.getTipo() != TipoUsuario.BIBLIOTECARIO) {
                validarSinPendientes(id, "No se puede desactivar");
            } else if (Boolean.TRUE.equals(u.getEstado())) {
                validarQueQuedeOtroBibliotecario(id);
            }
        }
        u.setEstado(activo);
        u = usuarioRepository.save(u);
        publicar(activo ? UsuarioEvento.Tipo.USUARIO_ACTUALIZADO : UsuarioEvento.Tipo.USUARIO_DESACTIVADO, u);
        return UsuarioResponse.de(u);
    }

    // P4: contraseña temporal para un usuario que la olvidó o quedó bloqueado. Solo se guarda su hash BCrypt.
    @Transactional
    public RestablecerPasswordResponse restablecerPassword(Integer id, Integer usuCodigoActual) {
        if (id.equals(usuCodigoActual)) {
            throw new ReglaNegocioException("USAR_CAMBIAR_PASSWORD", "Para tu propia cuenta usa Cambiar contraseña");
        }
        Usuario u = buscar(id);
        if (!Boolean.TRUE.equals(u.getEstado())) {
            throw new ReglaNegocioException("USUARIO_INACTIVO",
                    "El usuario está inactivo; actívelo antes de restablecer su contraseña");
        }
        LocalDateTime ahora = LocalDateTime.now(clock);
        boolean estabaBloqueada = u.getBloqueadoHasta() != null && ahora.isBefore(u.getBloqueadoHasta());

        String temporal = generadorPassword.generar();   // mismo generador que la contraseña inicial
        u.setPassword(passwordEncoder.encode(temporal));
        u.setDebeCambiarPassword(true);
        u.setIntentosFallidos(0);
        u.setBloqueadoHasta(null);                        // también desbloquea la cuenta
        usuarioRepository.save(u);
        return new RestablecerPasswordResponse(u.getCodigo(), temporal, estabaBloqueada);
    }

    // RN08: sin préstamos activos ni reservas pendientes (consulta a ms-prestamos; 503 si no responde)
    private void validarSinPendientes(Integer id, String accion) {
        PendientesDto p = prestamosGateway.pendientes(id);
        if (p.prestamosActivos() > 0 || p.reservasPendientes() > 0) {
            throw new ReglaNegocioException("RN08", accion + ": tiene " + p.prestamosActivos()
                    + " préstamo(s) activo(s) y " + p.reservasPendientes() + " reserva(s) pendiente(s)");
        }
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

    // Se envía a RabbitMQ solo si la transacción hace commit (PublicadorUsuarios, AFTER_COMMIT)
    private void publicar(UsuarioEvento.Tipo tipo, Usuario u) {
        eventos.publishEvent(UsuarioEvento.de(tipo, u, LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS)));
    }

    private Usuario buscar(Integer id) {
        return usuarioRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("USUARIO_NO_ENCONTRADO", "No existe el usuario " + id));
    }

    private record DatosNormalizados(String nombres, String apellidos, String correo) { }

    // Normaliza y vuelve a validar la longitud: " A " pasa el @Pattern pero queda en 1 carácter (CHECK de la BD)
    private static DatosNormalizados normalizar(UsuarioRequest req) {
        String nombres = normalizarTexto(req.nombres());
        String apellidos = normalizarTexto(req.apellidos());
        if (nombres.length() < 2) {
            throw new DatoInvalidoException("NOMBRES_INVALIDOS", "Los nombres deben tener al menos 2 letras (sin contar espacios sobrantes)");
        }
        if (apellidos.length() < 2) {
            throw new DatoInvalidoException("APELLIDOS_INVALIDOS", "Los apellidos deben tener al menos 2 letras (sin contar espacios sobrantes)");
        }
        return new DatosNormalizados(nombres, apellidos, normalizarCorreo(req.correo()));
    }

    private static void copiarDatos(UsuarioRequest req, DatosNormalizados datos, Usuario u) {
        u.setCodigoUniversitario(req.codigoUniversitario());
        u.setDni(req.dni());
        u.setNombres(datos.nombres());
        u.setApellidos(datos.apellidos());
        u.setCorreo(datos.correo());
        u.setTipo(req.tipo());
    }

    private static String normalizarTexto(String s) {
        return s.trim().replaceAll("\\s+", " ");
    }

    private static String normalizarCorreo(String s) {
        return s.trim().toLowerCase();
    }
}
