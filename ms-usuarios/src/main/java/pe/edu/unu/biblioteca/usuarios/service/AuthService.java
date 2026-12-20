package pe.edu.unu.biblioteca.usuarios.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.unu.biblioteca.usuarios.dto.LoginResponse;
import pe.edu.unu.biblioteca.usuarios.entity.Usuario;
import pe.edu.unu.biblioteca.usuarios.entity.Verificacion;
import pe.edu.unu.biblioteca.usuarios.exception.AccesoDenegadoException;
import pe.edu.unu.biblioteca.usuarios.exception.DatoInvalidoException;
import pe.edu.unu.biblioteca.usuarios.exception.NoAutenticadoException;
import pe.edu.unu.biblioteca.usuarios.exception.RecursoNoEncontradoException;
import pe.edu.unu.biblioteca.usuarios.repository.UsuarioRepository;
import pe.edu.unu.biblioteca.usuarios.repository.VerificacionRepository;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;

@Service
public class AuthService {

    static final String CREDENCIALES_INVALIDAS = "Correo o contraseña incorrectos";

    private final UsuarioRepository usuarioRepository;
    private final VerificacionRepository verificacionRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final Clock clock;
    private final int maxIntentos;
    private final int minutosBloqueo;

    public AuthService(UsuarioRepository usuarioRepository, VerificacionRepository verificacionRepository,
                       PasswordEncoder passwordEncoder, JwtService jwtService,
                       Clock clock, @Value("${seguridad.max-intentos}") int maxIntentos,
                       @Value("${seguridad.minutos-bloqueo}") int minutosBloqueo) {
        this.usuarioRepository = usuarioRepository;
        this.verificacionRepository = verificacionRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.clock = clock;
        this.maxIntentos = maxIntentos;
        this.minutosBloqueo = minutosBloqueo;
    }

    // CU-01. noRollbackFor: el intento fallido se guarda aunque se lance la excepción
    @Transactional(noRollbackFor = NoAutenticadoException.class)
    public LoginResponse login(String correo, String password) {
        Usuario u = usuarioRepository.findByCorreo(correo.trim())
                .orElseThrow(() -> new NoAutenticadoException(CREDENCIALES_INVALIDAS));
        LocalDateTime ahora = ahora();

        // Actividad CU-01, paso 3: existe, está activo y no está bloqueado, antes de comparar la contraseña
        if (!Boolean.TRUE.equals(u.getEstado())) {
            throw new AccesoDenegadoException("CUENTA_DESACTIVADA", "La cuenta está desactivada; acérquese a la biblioteca");
        }

        if (u.getBloqueadoHasta() != null) {
            if (ahora.isBefore(u.getBloqueadoHasta())) {
                throw new NoAutenticadoException("CUENTA_BLOQUEADA", "Cuenta bloqueada por intentos fallidos; intente después de las "
                        + u.getBloqueadoHasta().format(DateTimeFormatter.ofPattern("HH:mm")));
            }
            u.setBloqueadoHasta(null);       // el bloqueo ya venció
            u.setIntentosFallidos(0);
        }

        if (!passwordEncoder.matches(password, u.getPassword())) {
            int intentos = u.getIntentosFallidos() + 1;
            u.setIntentosFallidos(Math.min(intentos, maxIntentos));
            if (intentos >= maxIntentos) {
                u.setBloqueadoHasta(ahora.plusMinutes(minutosBloqueo));
            }
            usuarioRepository.save(u);
            throw new NoAutenticadoException(CREDENCIALES_INVALIDAS);
        }

        // Registro por cuenta propia: hasta ingresar el código enviado al correo institucional no hay sesión
        if (verificacionRepository.findById(u.getCodigo())
                .filter(v -> v.getProposito() == Verificacion.Proposito.REGISTRO).isPresent()) {
            throw new AccesoDenegadoException("CUENTA_NO_VERIFICADA",
                    "Tu cuenta aún no está verificada: ingresa el código que enviamos a tu correo institucional");
        }

        u.setIntentosFallidos(0);
        u.setBloqueadoHasta(null);
        usuarioRepository.save(u);
        return sesionPara(u);
    }

    // Token y datos de sesión (también al terminar el registro: se ingresa sin volver a escribir la contraseña)
    public LoginResponse sesionPara(Usuario u) {
        return new LoginResponse(jwtService.generar(u), "Bearer", jwtService.segundosDeVigencia(), u.getCodigo(),
                u.getNombres() + " " + u.getApellidos(), u.getTipo().name(), Boolean.TRUE.equals(u.getDebeCambiarPassword()));
    }

    // Primer ingreso o cambio voluntario (PATCH /api/usuarios/{id}/password)
    @Transactional
    public void cambiarPassword(Integer usuCodigo, String passwordActual, String passwordNueva) {
        Usuario u = usuarioRepository.findById(usuCodigo)
                .orElseThrow(() -> new RecursoNoEncontradoException("USUARIO_NO_ENCONTRADO", "No existe el usuario " + usuCodigo));
        if (!passwordEncoder.matches(passwordActual, u.getPassword())) {
            throw new DatoInvalidoException("PASSWORD_ACTUAL_INCORRECTA", "La contraseña actual no es correcta");
        }
        if (passwordActual.equals(passwordNueva)) {
            throw new DatoInvalidoException("PASSWORD_REPETIDA", "La nueva contraseña debe ser distinta de la actual");
        }
        u.setPassword(passwordEncoder.encode(passwordNueva));
        u.setDebeCambiarPassword(false);
        usuarioRepository.save(u);
    }

    private LocalDateTime ahora() {
        return LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS);
    }
}
