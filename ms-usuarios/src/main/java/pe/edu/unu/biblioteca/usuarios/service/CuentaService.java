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
import pe.edu.unu.biblioteca.usuarios.entity.Padron;
import pe.edu.unu.biblioteca.usuarios.entity.TipoUsuario;
import pe.edu.unu.biblioteca.usuarios.entity.Usuario;
import pe.edu.unu.biblioteca.usuarios.entity.Verificacion;
import pe.edu.unu.biblioteca.usuarios.entity.Verificacion.Proposito;
import pe.edu.unu.biblioteca.usuarios.event.CodigoCuentaEvento;
import pe.edu.unu.biblioteca.usuarios.event.UsuarioEvento;
import pe.edu.unu.biblioteca.usuarios.exception.DatoInvalidoException;
import pe.edu.unu.biblioteca.usuarios.exception.ReglaNegocioException;
import pe.edu.unu.biblioteca.usuarios.repository.PadronRepository;
import pe.edu.unu.biblioteca.usuarios.repository.UsuarioRepository;
import pe.edu.unu.biblioteca.usuarios.repository.VerificacionRepository;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

// Autoservicio de la cuenta (rediseño, fase 3). Nadie depende del bibliotecario:
//  1. registro: el alumno o docente prueba que es de la UNU (código + DNI contra el padrón) y recibe un
//     código en su correo INSTITUCIONAL; solo quien lee ese correo puede activar la cuenta.
//  2. verificación: con el código la cuenta queda activa, se avisa a los demás servicios y se inicia sesión.
//  3. recuperación: código al correo de la cuenta para poner una contraseña nueva.
@Slf4j
@Service
@RequiredArgsConstructor
public class CuentaService {

    static final int MINUTOS_VIGENCIA = 15;
    static final int MAX_INTENTOS = 5;
    static final int SEGUNDOS_ENTRE_ENVIOS = 60;

    private final UsuarioRepository usuarioRepository;
    private final PadronRepository padronRepository;
    private final VerificacionRepository verificacionRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthService authService;
    private final ApplicationEventPublisher eventos;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    // ---------- 1. Registro ----------

    @Transactional
    public RegistroResponse registrar(String codigoUniversitario, String dni, String password) {
        Padron p = padronRepository.findById(codigoUniversitario)
                .filter(x -> x.getDni().equals(dni))
                .orElseThrow(() -> new ReglaNegocioException("NO_FIGURA_EN_PADRON",
                        "El código universitario y el DNI no coinciden con el padrón de la UNU"));
        if (!Boolean.TRUE.equals(p.getVigente())) {
            throw new ReglaNegocioException("NO_VIGENTE", p.getTipo() == TipoUsuario.DOCENTE
                    ? "No figuras como docente en actividad en el periodo " + p.getPeriodo()
                    : "No figuras como alumno matriculado en el periodo " + p.getPeriodo());
        }

        Usuario u = usuarioRepository.findByCodigoUniversitario(codigoUniversitario).orElse(null);
        if (u == null) {
            u = new Usuario();
            u.setCodigoUniversitario(p.getCodigoUniversitario());
            u.setDni(p.getDni());
            u.setNombres(p.getNombres());
            u.setApellidos(p.getApellidos());
            u.setCorreo(p.getCorreoInstitucional());
            u.setTipo(p.getTipo());
            u.setEstado(true);
            u.setDebeCambiarPassword(false);   // la contraseña la eligió el propio usuario
            u.setIntentosFallidos(0);
        } else if (!pendiente(u, Proposito.REGISTRO)) {
            throw new ReglaNegocioException("YA_REGISTRADO", "Ya tienes una cuenta. Ingresa con tu correo "
                    + enmascarar(u.getCorreo()) + " o recupera tu contraseña");
        }
        // Si la cuenta existía sin verificar (registro a medias, o alguien usó tus datos), se reemplaza la
        // contraseña y se manda un código nuevo: solo el dueño del correo institucional podrá activarla.
        u.setPassword(passwordEncoder.encode(password));
        try {
            u = usuarioRepository.saveAndFlush(u);
        } catch (DataIntegrityViolationException e) {
            throw new ReglaNegocioException("DATO_DUPLICADO",
                    "Ya existe una cuenta con ese DNI o correo; acércate a la biblioteca");
        }
        enviarCodigo(u, Proposito.REGISTRO);
        return new RegistroResponse(u.getCodigoUniversitario(), enmascarar(u.getCorreo()), MINUTOS_VIGENCIA);
    }

    // ---------- 2. Verificación ----------

    // noRollbackFor: el intento fallido se guarda aunque se lance la excepción
    @Transactional(noRollbackFor = DatoInvalidoException.class)
    public LoginResponse verificar(String codigoUniversitario, String codigo) {
        Usuario u = usuarioRepository.findByCodigoUniversitario(codigoUniversitario)
                .orElseThrow(() -> sinCodigoPendiente("No hay un registro pendiente para ese código universitario"));
        Verificacion v = verificacionRepository.findById(u.getCodigo())
                .filter(x -> x.getProposito() == Proposito.REGISTRO)
                .orElseThrow(() -> sinCodigoPendiente("Tu cuenta ya está verificada; ingresa con tu correo "
                        + enmascarar(u.getCorreo())));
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
                .filter(x -> pendiente(x, Proposito.REGISTRO))
                .orElseThrow(() -> sinCodigoPendiente("No hay un registro pendiente para ese código universitario"));
        enviarCodigo(u, Proposito.REGISTRO);
        return new RegistroResponse(u.getCodigoUniversitario(), enmascarar(u.getCorreo()), MINUTOS_VIGENCIA);
    }

    // ---------- 3. Recuperación de contraseña ----------

    // Siempre responde lo mismo: no revela si el correo tiene cuenta
    @Transactional
    public void recuperar(String correo) {
        usuarioRepository.findByCorreo(correo.trim())
                .filter(u -> Boolean.TRUE.equals(u.getEstado()))
                .filter(u -> !pendiente(u, Proposito.REGISTRO))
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

    // ---------- Apoyo ----------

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
        v.setExpira(ahora.plusMinutes(MINUTOS_VIGENCIA));
        v.setIntentos(0);
        v.setEnviado(ahora);
        verificacionRepository.save(v);
        eventos.publishEvent(CodigoCuentaEvento.de(proposito, u, codigo, MINUTOS_VIGENCIA, ahora));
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
