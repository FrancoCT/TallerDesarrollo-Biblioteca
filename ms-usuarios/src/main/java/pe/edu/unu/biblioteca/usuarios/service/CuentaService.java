package pe.edu.unu.biblioteca.usuarios.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.unu.biblioteca.usuarios.dto.LoginResponse;
import pe.edu.unu.biblioteca.usuarios.dto.RegistroResponse;
import pe.edu.unu.biblioteca.usuarios.entity.PadronAlumno;
import pe.edu.unu.biblioteca.usuarios.entity.PadronPersonal;
import pe.edu.unu.biblioteca.usuarios.entity.PadronPersonal.Cargo;
import pe.edu.unu.biblioteca.usuarios.entity.TipoUsuario;
import pe.edu.unu.biblioteca.usuarios.entity.Usuario;
import pe.edu.unu.biblioteca.usuarios.entity.Verificacion;
import pe.edu.unu.biblioteca.usuarios.entity.Verificacion.Proposito;
import pe.edu.unu.biblioteca.usuarios.event.CodigoCuentaEvento;
import pe.edu.unu.biblioteca.usuarios.event.UsuarioEvento;
import pe.edu.unu.biblioteca.usuarios.exception.DatoInvalidoException;
import pe.edu.unu.biblioteca.usuarios.exception.ReglaNegocioException;
import pe.edu.unu.biblioteca.usuarios.repository.PadronAlumnoRepository;
import pe.edu.unu.biblioteca.usuarios.repository.PadronPersonalRepository;
import pe.edu.unu.biblioteca.usuarios.repository.UsuarioRepository;
import pe.edu.unu.biblioteca.usuarios.repository.VerificacionRepository;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

// Autoservicio de la cuenta (rediseño, fase 3). Nadie depende del bibliotecario:
//  1. registro: el alumno (padrón de alumnos) o el docente (padrón de personal) prueba que es de la UNU con
//     código + DNI y recibe un código en su correo INSTITUCIONAL; solo quien lee ese correo activa la cuenta.
//  2. verificación: con el código la cuenta queda activa, se avisa a los demás servicios y se inicia sesión.
//  3. recuperación: código al correo de la cuenta para poner una contraseña nueva.
//  4. bibliotecarios: no se registran solos. Otro bibliotecario los da de alta (deben figurar en el padrón de
//     personal con ese cargo) y ellos crean su contraseña con el código que llega a su correo institucional.
@Slf4j
@Service
@RequiredArgsConstructor
public class CuentaService {

    static final int MINUTOS_VIGENCIA = 15;
    static final int MINUTOS_ACTIVACION = 24 * 60;   // la invitación puede leerse al día siguiente
    static final int MAX_INTENTOS = 5;
    static final int SEGUNDOS_ENTRE_ENVIOS = 60;

    private final UsuarioRepository usuarioRepository;
    private final PadronAlumnoRepository padronAlumnos;
    private final PadronPersonalRepository padronPersonal;
    private final VerificacionRepository verificacionRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthService authService;
    private final ApplicationEventPublisher eventos;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    // ---------- 1. Registro ----------

    // Datos que se copian del padrón a la cuenta (nadie los escribe a mano)
    record DatosPadron(String codigo, String dni, String nombres, String apellidos, String correo, TipoUsuario tipo) {
        static DatosPadron de(PadronAlumno a) {
            return new DatosPadron(a.getCodigoUniversitario(), a.getDni(), a.getNombres(), a.getApellidos(),
                    a.getCorreoInstitucional(), TipoUsuario.ALUMNO);
        }

        static DatosPadron de(PadronPersonal p, TipoUsuario tipo) {
            return new DatosPadron(p.getCodigo(), p.getDni(), p.getNombres(), p.getApellidos(),
                    p.getCorreoInstitucional(), tipo);
        }
    }

    // Alumno matriculado (padrón de alumnos) o docente en actividad (padrón de personal)
    private DatosPadron lectorDelPadron(String codigo, String dni) {
        PadronAlumno a = padronAlumnos.findById(codigo).filter(x -> x.getDni().equals(dni)).orElse(null);
        if (a != null) {
            if (!Boolean.TRUE.equals(a.getMatriculado())) {
                throw new ReglaNegocioException("NO_VIGENTE", "No figuras como alumno matriculado en el periodo " + a.getPeriodo());
            }
            return DatosPadron.de(a);
        }
        PadronPersonal p = padronPersonal.findById(codigo).filter(x -> x.getDni().equals(dni))
                .orElseThrow(() -> new ReglaNegocioException("NO_FIGURA_EN_PADRON",
                        "El código y el DNI no coinciden con el padrón de alumnos ni con el de docentes de la UNU"));
        if (p.getCargo() == Cargo.BIBLIOTECARIO) {
            throw new ReglaNegocioException("SOLO_LECTORES",
                    "Las cuentas de bibliotecario las da de alta la biblioteca; revisa tu correo institucional");
        }
        if (p.getCargo() != Cargo.DOCENTE) {
            throw new ReglaNegocioException("SOLO_LECTORES", "Solo alumnos y docentes pueden crear una cuenta en la biblioteca");
        }
        if (!Boolean.TRUE.equals(p.getEnActividad())) {
            throw new ReglaNegocioException("NO_VIGENTE", "No figuras como docente en actividad en la UNU");
        }
        return DatosPadron.de(p, TipoUsuario.DOCENTE);
    }

    private static Usuario nuevaCuenta(DatosPadron d) {
        Usuario u = new Usuario();
        u.setCodigoUniversitario(d.codigo());
        u.setDni(d.dni());
        u.setNombres(d.nombres());
        u.setApellidos(d.apellidos());
        u.setCorreo(d.correo());
        u.setTipo(d.tipo());
        u.setEstado(true);
        u.setDebeCambiarPassword(false);   // la contraseña la elige el propio usuario
        u.setIntentosFallidos(0);
        return u;
    }

    private Usuario guardar(Usuario u) {
        try {
            return usuarioRepository.saveAndFlush(u);
        } catch (DataIntegrityViolationException e) {
            throw new ReglaNegocioException("DATO_DUPLICADO",
                    "Ya existe una cuenta con ese DNI o correo; acércate a la biblioteca");
        }
    }

    @Transactional
    public RegistroResponse registrar(String codigoUniversitario, String dni, String password) {
        DatosPadron d = lectorDelPadron(codigoUniversitario, dni);

        Usuario u = usuarioRepository.findByCodigoUniversitario(codigoUniversitario).orElse(null);
        if (u == null) {
            u = nuevaCuenta(d);
        } else if (!pendiente(u, Proposito.REGISTRO)) {
            throw new ReglaNegocioException("YA_REGISTRADO", "Ya tienes una cuenta. Ingresa con tu correo "
                    + enmascarar(u.getCorreo()) + " o recupera tu contraseña");
        }
        // Si la cuenta existía sin verificar (registro a medias, o alguien usó tus datos), se reemplaza la
        // contraseña y se manda un código nuevo: solo el dueño del correo institucional podrá activarla.
        u.setPassword(passwordEncoder.encode(password));
        u = guardar(u);
        enviarCodigo(u, Proposito.REGISTRO);
        return respuesta(u, Proposito.REGISTRO);
    }

    // ---------- 2. Verificación ----------

    // noRollbackFor: el intento fallido se guarda aunque se lance la excepción
    @Transactional(noRollbackFor = DatoInvalidoException.class)
    public LoginResponse verificar(String codigoUniversitario, String codigo) {
        Usuario u = usuarioRepository.findByCodigoUniversitario(codigoUniversitario)
                .orElseThrow(() -> sinCodigoPendiente("No hay un registro pendiente para ese código universitario"));
        Verificacion v = verificacionRepository.findById(u.getCodigo())
                .filter(x -> x.getProposito() == Proposito.REGISTRO)
                .orElseThrow(() -> sinCodigoPendiente(pendiente(u, Proposito.ACTIVACION)
                        ? "Tu cuenta la dio de alta la biblioteca: actívala creando tu contraseña"
                        : "Tu cuenta ya está verificada; ingresa con tu correo " + enmascarar(u.getCorreo())));
        comprobar(v, codigo);

        verificacionRepository.delete(v);
        // Recién ahora la cuenta existe para el resto del sistema (ms-prestamos guarda su copia del lector)
        eventos.publishEvent(UsuarioEvento.de(UsuarioEvento.Tipo.USUARIO_REGISTRADO, u, ahora()));
        log.info("Cuenta {} verificada", u.getCodigo());
        return authService.sesionPara(u);
    }

    @Transactional
    public RegistroResponse reenviarCodigo(String codigoUniversitario) {
        Usuario u = usuarioRepository.findByCodigoUniversitario(codigoUniversitario)
                .filter(this::sinVerificar)
                .orElseThrow(() -> sinCodigoPendiente("No hay un registro pendiente para ese código universitario"));
        Proposito proposito = pendiente(u, Proposito.ACTIVACION) ? Proposito.ACTIVACION : Proposito.REGISTRO;
        enviarCodigo(u, proposito);
        return respuesta(u, proposito);
    }

    // ---------- 3. Recuperación de contraseña ----------

    // Siempre responde lo mismo: no revela si el correo tiene cuenta
    @Transactional
    public void recuperar(String correo) {
        usuarioRepository.findByCorreo(correo.trim())
                .filter(u -> Boolean.TRUE.equals(u.getEstado()))
                .filter(u -> !sinVerificar(u))
                .ifPresent(u -> {
                    try {
                        enviarCodigo(u, Proposito.RECUPERACION);
                    } catch (ReglaNegocioException e) {   // pidió otro código hace menos de 60 s
                        log.info("Recuperación de {} ignorada: {}", u.getCodigo(), e.getMessage());
                    }
                });
    }

    @Transactional(noRollbackFor = DatoInvalidoException.class)
    public void restablecer(String correo, String codigo, String passwordNueva) {
        Usuario u = usuarioRepository.findByCorreo(correo.trim())
                .orElseThrow(() -> sinCodigoPendiente("Primero pide un código de recuperación"));
        Verificacion v = verificacionRepository.findById(u.getCodigo())
                .filter(x -> x.getProposito() == Proposito.RECUPERACION)
                .orElseThrow(() -> sinCodigoPendiente("Primero pide un código de recuperación"));
        comprobar(v, codigo);

        verificacionRepository.delete(v);
        u.setPassword(passwordEncoder.encode(passwordNueva));
        u.setDebeCambiarPassword(false);
        u.setIntentosFallidos(0);
        u.setBloqueadoHasta(null);   // también desbloquea la cuenta
        usuarioRepository.save(u);
    }

    // ---------- 4. Bibliotecarios: alta por otro bibliotecario + activación por correo ----------

    // Solo se escribe el código: el resto sale del padrón de personal (cargo BIBLIOTECARIO y en actividad).
    // Si ya se dio de alta y aún no la activa, se le envía un código nuevo.
    @Transactional
    public RegistroResponse altaBibliotecario(String codigo) {
        PadronPersonal p = padronPersonal.findById(codigo)
                .filter(x -> x.getCargo() == Cargo.BIBLIOTECARIO)
                .orElseThrow(() -> new ReglaNegocioException("NO_FIGURA_EN_PADRON",
                        "Ese código no figura como bibliotecario en el padrón de personal de la UNU"));
        if (!Boolean.TRUE.equals(p.getEnActividad())) {
            throw new ReglaNegocioException("NO_VIGENTE", "Esa persona no figura en actividad en el padrón de personal");
        }
        Usuario u = usuarioRepository.findByCodigoUniversitario(codigo).orElse(null);
        if (u == null) {
            u = nuevaCuenta(DatosPadron.de(p, TipoUsuario.BIBLIOTECARIO));
            // Nadie conoce esta contraseña: la cuenta no sirve hasta que su dueño cree la suya con el código
            u.setPassword(passwordEncoder.encode(UUID.randomUUID().toString()));
            u = guardar(u);
        } else if (!pendiente(u, Proposito.ACTIVACION)) {
            throw new ReglaNegocioException("YA_REGISTRADO", "Esa persona ya tiene una cuenta");
        }
        enviarCodigo(u, Proposito.ACTIVACION);
        log.info("Bibliotecario {} dado de alta; falta que active su cuenta", u.getCodigo());
        return respuesta(u, Proposito.ACTIVACION);
    }

    // El bibliotecario dado de alta crea su contraseña con el código de su correo e inicia sesión
    @Transactional(noRollbackFor = DatoInvalidoException.class)
    public LoginResponse activar(String codigoUniversitario, String codigo, String password) {
        Usuario u = usuarioRepository.findByCodigoUniversitario(codigoUniversitario)
                .orElseThrow(() -> sinCodigoPendiente("No hay una cuenta por activar con ese código"));
        Verificacion v = verificacionRepository.findById(u.getCodigo())
                .filter(x -> x.getProposito() == Proposito.ACTIVACION)
                .orElseThrow(() -> sinCodigoPendiente("No hay una cuenta por activar con ese código"));
        comprobar(v, codigo);

        verificacionRepository.delete(v);
        u.setPassword(passwordEncoder.encode(password));
        u.setIntentosFallidos(0);
        u.setBloqueadoHasta(null);
        usuarioRepository.save(u);
        eventos.publishEvent(UsuarioEvento.de(UsuarioEvento.Tipo.USUARIO_REGISTRADO, u, ahora()));
        log.info("Cuenta {} activada", u.getCodigo());
        return authService.sesionPara(u);
    }

    // ---------- Apoyo ----------

    private RegistroResponse respuesta(Usuario u, Proposito proposito) {
        return new RegistroResponse(u.getCodigoUniversitario(), enmascarar(u.getCorreo()), minutosDe(proposito));
    }

    private static int minutosDe(Proposito proposito) {
        return proposito == Proposito.ACTIVACION ? MINUTOS_ACTIVACION : MINUTOS_VIGENCIA;
    }

    // Cuenta creada pero nunca verificada (registro a medias o alta de bibliotecario sin activar)
    private boolean sinVerificar(Usuario u) {
        return verificacionRepository.findById(u.getCodigo())
                .map(v -> v.getProposito() != Proposito.RECUPERACION)
                .orElse(false);
    }

    private boolean pendiente(Usuario u, Proposito proposito) {
        return verificacionRepository.findById(u.getCodigo())
                .map(v -> v.getProposito() == proposito)
                .orElse(false);
    }

    // Genera el código, guarda SOLO su hash y pide a ms-notificaciones que lo envíe (después del commit)
    private void enviarCodigo(Usuario u, Proposito proposito) {
        LocalDateTime ahora = ahora();
        Verificacion v = verificacionRepository.findById(u.getCodigo()).orElseGet(Verificacion::new);
        if (v.getEnviado() != null && ahora.isBefore(v.getEnviado().plusSeconds(SEGUNDOS_ENTRE_ENVIOS))) {
            throw new ReglaNegocioException("ESPERE", "Ya te enviamos un código; espera un minuto antes de pedir otro");
        }
        String codigo = String.format("%06d", random.nextInt(1_000_000));
        v.setUsuCodigo(u.getCodigo());
        v.setProposito(proposito);
        v.setCodigoHash(passwordEncoder.encode(codigo));
        v.setExpira(ahora.plusMinutes(minutosDe(proposito)));
        v.setIntentos(0);
        v.setEnviado(ahora);
        verificacionRepository.save(v);
        eventos.publishEvent(CodigoCuentaEvento.de(proposito, u, codigo, minutosDe(proposito), ahora));
    }

    private void comprobar(Verificacion v, String codigo) {
        if (v.getIntentos() >= MAX_INTENTOS) {
            throw new ReglaNegocioException("DEMASIADOS_INTENTOS",
                    "Ingresaste un código incorrecto " + MAX_INTENTOS + " veces; pide un código nuevo");
        }
        if (ahora().isAfter(v.getExpira())) {
            throw new ReglaNegocioException("CODIGO_VENCIDO", "El código venció; pide uno nuevo");
        }
        if (!passwordEncoder.matches(codigo, v.getCodigoHash())) {
            v.setIntentos(v.getIntentos() + 1);
            verificacionRepository.save(v);
            int quedan = MAX_INTENTOS - v.getIntentos();
            throw new DatoInvalidoException("CODIGO_INCORRECTO", quedan > 0
                    ? "El código no es correcto; te quedan " + quedan + " intento(s)"
                    : "El código no es correcto; pide un código nuevo");
        }
    }

    private static ReglaNegocioException sinCodigoPendiente(String mensaje) {
        return new ReglaNegocioException("SIN_CODIGO_PENDIENTE", mensaje);
    }

    // ana.rios@unu.edu.pe -> an***@unu.edu.pe
    static String enmascarar(String correo) {
        int arroba = correo.indexOf('@');
        String usuario = correo.substring(0, arroba);
        return usuario.substring(0, Math.min(2, usuario.length())) + "***" + correo.substring(arroba);
    }

    private LocalDateTime ahora() {
        return LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS);
    }
}
