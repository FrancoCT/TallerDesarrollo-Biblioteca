package pe.edu.unu.biblioteca.usuarios.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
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

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CuentaServiceTest {

    static final BCryptPasswordEncoder ENCODER = new BCryptPasswordEncoder(4);   // rápido para pruebas
    // 01/11/2026 10:00 en Lima
    static final Clock RELOJ = Clock.fixed(Instant.parse("2026-11-01T15:00:00Z"), ZoneId.of("America/Lima"));
    static final LocalDateTime AHORA = LocalDateTime.now(RELOJ);

    @Mock UsuarioRepository usuarioRepository;
    @Mock PadronRepository padronRepository;
    @Mock VerificacionRepository verificacionRepository;
    @Mock AuthService authService;
    @Mock ApplicationEventPublisher eventos;

    CuentaService service;

    @BeforeEach
    void setUp() {
        service = new CuentaService(usuarioRepository, padronRepository, verificacionRepository, ENCODER,
                authService, eventos, RELOJ);
    }

    private Padron lucia(boolean vigente, TipoUsuario tipo) {
        Padron p = new Padron();
        p.setCodigoUniversitario("2026000101");
        p.setDni("71000101");
        p.setNombres("Lucía");
        p.setApellidos("Mendoza Ruiz");
        p.setCorreoInstitucional("lucia.mendoza@unu.edu.pe");
        p.setTipo(tipo);
        p.setVigente(vigente);
        p.setPeriodo("2026-II");
        return p;
    }

    private Usuario cuenta(int id) {
        Usuario u = new Usuario();
        u.setCodigo(id);
        u.setCodigoUniversitario("2026000101");
        u.setDni("71000101");
        u.setNombres("Lucía");
        u.setApellidos("Mendoza Ruiz");
        u.setCorreo("lucia.mendoza@unu.edu.pe");
        u.setTipo(TipoUsuario.ALUMNO);
        u.setEstado(true);
        u.setIntentosFallidos(0);
        u.setPassword(ENCODER.encode("Vieja2026"));
        return u;
    }

    private Verificacion pendiente(int id, Proposito proposito, String codigo) {
        Verificacion v = new Verificacion();
        v.setUsuCodigo(id);
        v.setProposito(proposito);
        v.setCodigoHash(ENCODER.encode(codigo));
        v.setExpira(AHORA.plusMinutes(10));
        v.setIntentos(0);
        v.setEnviado(AHORA.minusMinutes(5));
        return v;
    }

    private void guardadoConId(int id) {
        when(usuarioRepository.saveAndFlush(any(Usuario.class))).thenAnswer(inv -> {
            Usuario u = inv.getArgument(0);
            u.setCodigo(id);
            return u;
        });
    }

    private <T> T eventoPublicado(Class<T> tipo) {
        ArgumentCaptor<Object> c = ArgumentCaptor.forClass(Object.class);
        verify(eventos, atLeastOnce()).publishEvent(c.capture());
        return c.getAllValues().stream().filter(tipo::isInstance).map(tipo::cast).findFirst().orElseThrow();
    }

    private Verificacion verificacionGuardada() {
        ArgumentCaptor<Verificacion> c = ArgumentCaptor.forClass(Verificacion.class);
        verify(verificacionRepository).save(c.capture());
        return c.getValue();
    }

    // ---------- Registro ----------

    @Test
    void alumnoDelPadronSeRegistraConSusDatosYRecibeCodigoEnSuCorreoInstitucional() {
        when(padronRepository.findById("2026000101")).thenReturn(Optional.of(lucia(true, TipoUsuario.ALUMNO)));
        when(usuarioRepository.findByCodigoUniversitario("2026000101")).thenReturn(Optional.empty());
        guardadoConId(9);

        RegistroResponse r = service.registrar("2026000101", "71000101", "MiClave2026");

        assertThat(r.correo()).isEqualTo("lu***@unu.edu.pe");
        assertThat(r.minutosVigencia()).isEqualTo(15);

        ArgumentCaptor<Usuario> cu = ArgumentCaptor.forClass(Usuario.class);
        verify(usuarioRepository).saveAndFlush(cu.capture());
        Usuario u = cu.getValue();
        assertThat(u.getNombres()).isEqualTo("Lucía");                    // los datos vienen del padrón
        assertThat(u.getCorreo()).isEqualTo("lucia.mendoza@unu.edu.pe");
        assertThat(u.getTipo()).isEqualTo(TipoUsuario.ALUMNO);
        assertThat(u.getDebeCambiarPassword()).isFalse();
        assertThat(ENCODER.matches("MiClave2026", u.getPassword())).isTrue();

        CodigoCuentaEvento e = eventoPublicado(CodigoCuentaEvento.class);
        assertThat(e.tipo()).isEqualTo("CODIGO_VERIFICACION");
        assertThat(e.routingKey()).isEqualTo("cuenta.codigo-verificacion");
        assertThat(e.correo()).isEqualTo("lucia.mendoza@unu.edu.pe");
        assertThat(e.codigo()).matches("\\d{6}");

        Verificacion v = verificacionGuardada();
        assertThat(v.getProposito()).isEqualTo(Proposito.REGISTRO);
        assertThat(v.getCodigoHash()).isNotEqualTo(e.codigo());                // solo se guarda el hash
        assertThat(ENCODER.matches(e.codigo(), v.getCodigoHash())).isTrue();
        assertThat(v.getExpira()).isEqualTo(AHORA.plusMinutes(15));

        // Aún NO se avisa a los demás servicios: la cuenta no existe hasta verificarla
        verify(eventos, never()).publishEvent(any(UsuarioEvento.class));
    }

    @Test
    void docenteSigueLaMismaLogicaQueElAlumno() {
        when(padronRepository.findById("2026000101")).thenReturn(Optional.of(lucia(true, TipoUsuario.DOCENTE)));
        when(usuarioRepository.findByCodigoUniversitario("2026000101")).thenReturn(Optional.empty());
        guardadoConId(9);

        service.registrar("2026000101", "71000101", "MiClave2026");

        ArgumentCaptor<Usuario> cu = ArgumentCaptor.forClass(Usuario.class);
        verify(usuarioRepository).saveAndFlush(cu.capture());
        assertThat(cu.getValue().getTipo()).isEqualTo(TipoUsuario.DOCENTE);
    }

    @Test
    void codigoQueNoEstaEnElPadronDa409() {
        when(padronRepository.findById("2026000999")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.registrar("2026000999", "71000101", "MiClave2026"))
                .isInstanceOf(ReglaNegocioException.class)
                .hasFieldOrPropertyWithValue("codigo", "NO_FIGURA_EN_PADRON");
        verifyNoInteractions(usuarioRepository, eventos);
    }

    @Test
    void dniQueNoCoincideConElPadronDa409() {
        when(padronRepository.findById("2026000101")).thenReturn(Optional.of(lucia(true, TipoUsuario.ALUMNO)));

        assertThatThrownBy(() -> service.registrar("2026000101", "70000002", "MiClave2026"))
                .isInstanceOf(ReglaNegocioException.class)
                .hasFieldOrPropertyWithValue("codigo", "NO_FIGURA_EN_PADRON");
        verifyNoInteractions(usuarioRepository, eventos);
    }

    @Test
    void alumnoNoMatriculadoDa409() {
        when(padronRepository.findById("2026000101")).thenReturn(Optional.of(lucia(false, TipoUsuario.ALUMNO)));

        assertThatThrownBy(() -> service.registrar("2026000101", "71000101", "MiClave2026"))
                .isInstanceOf(ReglaNegocioException.class)
                .hasFieldOrPropertyWithValue("codigo", "NO_VIGENTE")
                .hasMessageContaining("alumno matriculado en el periodo 2026-II");
    }

    @Test
    void cuentaYaVerificadaDa409() {
        when(padronRepository.findById("2026000101")).thenReturn(Optional.of(lucia(true, TipoUsuario.ALUMNO)));
        when(usuarioRepository.findByCodigoUniversitario("2026000101")).thenReturn(Optional.of(cuenta(9)));
        when(verificacionRepository.findById(9)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.registrar("2026000101", "71000101", "MiClave2026"))
                .isInstanceOf(ReglaNegocioException.class)
                .hasFieldOrPropertyWithValue("codigo", "YA_REGISTRADO")
                .hasMessageContaining("lu***@unu.edu.pe");
        verify(usuarioRepository, never()).saveAndFlush(any());
    }

    // Registro a medias: se reemplaza la contraseña y se manda otro código (solo el dueño del correo activa)
    @Test
    void registroSinVerificarSePuedeRepetir() {
        Usuario u = cuenta(9);
        when(padronRepository.findById("2026000101")).thenReturn(Optional.of(lucia(true, TipoUsuario.ALUMNO)));
        when(usuarioRepository.findByCodigoUniversitario("2026000101")).thenReturn(Optional.of(u));
        when(verificacionRepository.findById(9)).thenReturn(Optional.of(pendiente(9, Proposito.REGISTRO, "111111")));
        when(usuarioRepository.saveAndFlush(u)).thenReturn(u);

        service.registrar("2026000101", "71000101", "Otra2026x");

        assertThat(ENCODER.matches("Otra2026x", u.getPassword())).isTrue();
        assertThat(ENCODER.matches("111111", verificacionGuardada().getCodigoHash())).isFalse();
    }

    @Test
    void pedirOtroCodigoAntesDeUnMinutoDa409() {
        Usuario u = cuenta(9);
        Verificacion v = pendiente(9, Proposito.REGISTRO, "111111");
        v.setEnviado(AHORA.minusSeconds(30));
        when(usuarioRepository.findByCodigoUniversitario("2026000101")).thenReturn(Optional.of(u));
        when(verificacionRepository.findById(9)).thenReturn(Optional.of(v));

        assertThatThrownBy(() -> service.reenviarCodigo("2026000101"))
                .isInstanceOf(ReglaNegocioException.class)
                .hasFieldOrPropertyWithValue("codigo", "ESPERE");
        verifyNoInteractions(eventos);
    }

    @Test
    void duplicadoEnLaBdDa409() {
        when(padronRepository.findById("2026000101")).thenReturn(Optional.of(lucia(true, TipoUsuario.ALUMNO)));
        when(usuarioRepository.findByCodigoUniversitario("2026000101")).thenReturn(Optional.empty());
        when(usuarioRepository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("uk"));

        assertThatThrownBy(() -> service.registrar("2026000101", "71000101", "MiClave2026"))
                .isInstanceOf(ReglaNegocioException.class)
                .hasFieldOrPropertyWithValue("codigo", "DATO_DUPLICADO");
    }

    // ---------- Verificación ----------

    @Test
    void codigoCorrectoActivaLaCuentaAvisaALosDemasEIniciaSesion() {
        Usuario u = cuenta(9);
        Verificacion v = pendiente(9, Proposito.REGISTRO, "246810");
        when(usuarioRepository.findByCodigoUniversitario("2026000101")).thenReturn(Optional.of(u));
        when(verificacionRepository.findById(9)).thenReturn(Optional.of(v));
        LoginResponse sesion = new LoginResponse("t", "Bearer", 1L, 9, "Lucía Mendoza Ruiz", "ALUMNO", false);
        when(authService.sesionPara(u)).thenReturn(sesion);

        assertThat(service.verificar("2026000101", "246810")).isSameAs(sesion);

        verify(verificacionRepository).delete(v);
        UsuarioEvento e = eventoPublicado(UsuarioEvento.class);
        assertThat(e.tipo()).isEqualTo("USUARIO_REGISTRADO");
        assertThat(e.usuCodigo()).isEqualTo(9);
    }

    @Test
    void codigoIncorrectoSumaIntentoYAvisaCuantosQuedan() {
        Usuario u = cuenta(9);
        Verificacion v = pendiente(9, Proposito.REGISTRO, "246810");
        when(usuarioRepository.findByCodigoUniversitario("2026000101")).thenReturn(Optional.of(u));
        when(verificacionRepository.findById(9)).thenReturn(Optional.of(v));

        assertThatThrownBy(() -> service.verificar("2026000101", "000000"))
                .isInstanceOf(DatoInvalidoException.class)
                .hasFieldOrPropertyWithValue("codigo", "CODIGO_INCORRECTO")
                .hasMessageContaining("4 intento");

        assertThat(v.getIntentos()).isEqualTo(1);
        verify(verificacionRepository).save(v);
        verifyNoInteractions(eventos, authService);
    }

    @Test
    void trasCincoIntentosNiElCodigoCorrectoSirve() {
        Usuario u = cuenta(9);
        Verificacion v = pendiente(9, Proposito.REGISTRO, "246810");
        v.setIntentos(5);
        when(usuarioRepository.findByCodigoUniversitario("2026000101")).thenReturn(Optional.of(u));
        when(verificacionRepository.findById(9)).thenReturn(Optional.of(v));

        assertThatThrownBy(() -> service.verificar("2026000101", "246810"))
                .hasFieldOrPropertyWithValue("codigo", "DEMASIADOS_INTENTOS");
    }

    @Test
    void codigoVencidoDa409() {
        Usuario u = cuenta(9);
        Verificacion v = pendiente(9, Proposito.REGISTRO, "246810");
        v.setExpira(AHORA.minusSeconds(1));
        when(usuarioRepository.findByCodigoUniversitario("2026000101")).thenReturn(Optional.of(u));
        when(verificacionRepository.findById(9)).thenReturn(Optional.of(v));

        assertThatThrownBy(() -> service.verificar("2026000101", "246810"))
                .hasFieldOrPropertyWithValue("codigo", "CODIGO_VENCIDO");
    }

    // Un código de recuperación no sirve para verificar el registro
    @Test
    void codigoDeOtroPropositoNoSirve() {
        Usuario u = cuenta(9);
        when(usuarioRepository.findByCodigoUniversitario("2026000101")).thenReturn(Optional.of(u));
        when(verificacionRepository.findById(9)).thenReturn(Optional.of(pendiente(9, Proposito.RECUPERACION, "246810")));

        assertThatThrownBy(() -> service.verificar("2026000101", "246810"))
                .hasFieldOrPropertyWithValue("codigo", "SIN_CODIGO_PENDIENTE");
    }

    // ---------- Recuperación ----------

    @Test
    void recuperarConCorreoInexistenteNoHaceNadaNiLoRevela() {
        when(usuarioRepository.findByCorreo("nadie@unu.edu.pe")).thenReturn(Optional.empty());

        service.recuperar(" nadie@unu.edu.pe ");

        verifyNoInteractions(eventos);
    }

    @Test
    void recuperarEnviaCodigoDeRecuperacion() {
        when(usuarioRepository.findByCorreo("lucia.mendoza@unu.edu.pe")).thenReturn(Optional.of(cuenta(9)));
        when(verificacionRepository.findById(9)).thenReturn(Optional.empty());

        service.recuperar("lucia.mendoza@unu.edu.pe");

        CodigoCuentaEvento e = eventoPublicado(CodigoCuentaEvento.class);
        assertThat(e.tipo()).isEqualTo("CODIGO_RECUPERACION");
        assertThat(e.routingKey()).isEqualTo("cuenta.codigo-recuperacion");
        assertThat(verificacionGuardada().getProposito()).isEqualTo(Proposito.RECUPERACION);
    }

    @Test
    void recuperarUnaCuentaDesactivadaNoEnviaNada() {
        Usuario u = cuenta(9);
        u.setEstado(false);
        when(usuarioRepository.findByCorreo("lucia.mendoza@unu.edu.pe")).thenReturn(Optional.of(u));

        service.recuperar("lucia.mendoza@unu.edu.pe");

        verifyNoInteractions(eventos);
    }

    @Test
    void restablecerCambiaLaContrasenaYDesbloquea() {
        Usuario u = cuenta(9);
        u.setIntentosFallidos(5);
        u.setBloqueadoHasta(AHORA.plusMinutes(10));
        u.setDebeCambiarPassword(true);
        Verificacion v = pendiente(9, Proposito.RECUPERACION, "975310");
        when(usuarioRepository.findByCorreo("lucia.mendoza@unu.edu.pe")).thenReturn(Optional.of(u));
        when(verificacionRepository.findById(9)).thenReturn(Optional.of(v));

        service.restablecer("lucia.mendoza@unu.edu.pe", "975310", "Nueva2026x");

        verify(verificacionRepository).delete(v);
        verify(usuarioRepository).save(u);
        assertThat(ENCODER.matches("Nueva2026x", u.getPassword())).isTrue();
        assertThat(u.getIntentosFallidos()).isZero();
        assertThat(u.getBloqueadoHasta()).isNull();
        assertThat(u.getDebeCambiarPassword()).isFalse();
    }

    @Test
    void restablecerSinCodigoPedidoDa409() {
        when(usuarioRepository.findByCorreo("lucia.mendoza@unu.edu.pe")).thenReturn(Optional.of(cuenta(9)));
        when(verificacionRepository.findById(9)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.restablecer("lucia.mendoza@unu.edu.pe", "975310", "Nueva2026x"))
                .hasFieldOrPropertyWithValue("codigo", "SIN_CODIGO_PENDIENTE");
    }

    @Test
    void enmascararDejaVerSoloElInicioDelCorreo() {
        assertThat(CuentaService.enmascarar("ana.rios@unu.edu.pe")).isEqualTo("an***@unu.edu.pe");
        assertThat(CuentaService.enmascarar("a@unu.edu.pe")).isEqualTo("a***@unu.edu.pe");
    }
}
