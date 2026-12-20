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
    @Mock PadronAlumnoRepository padronAlumnos;
    @Mock PadronPersonalRepository padronPersonal;
    @Mock VerificacionRepository verificacionRepository;
    @Mock AuthService authService;
    @Mock ApplicationEventPublisher eventos;

    CuentaService service;

    @BeforeEach
    void setUp() {
        service = new CuentaService(usuarioRepository, padronAlumnos, padronPersonal, verificacionRepository, ENCODER,
                authService, eventos, RELOJ);
    }

    private PadronAlumno lucia(boolean matriculada) {
        PadronAlumno p = new PadronAlumno();
        p.setCodigoUniversitario("2026000101");
        p.setDni("71000101");
        p.setNombres("Lucía");
        p.setApellidos("Mendoza Ruiz");
        p.setCorreoInstitucional("lucia.mendoza@unu.edu.pe");
        p.setPeriodo("2026-II");
        p.setMatriculado(matriculada);
        return p;
    }

    private PadronPersonal personal(String codigo, Cargo cargo, boolean enActividad) {
        PadronPersonal p = new PadronPersonal();
        p.setCodigo(codigo);
        p.setDni("71000105");
        p.setNombres("Marco");
        p.setApellidos("Quispe Lazo");
        p.setCorreoInstitucional("marco.quispe@unu.edu.pe");
        p.setCargo(cargo);
        p.setEnActividad(enActividad);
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
        when(padronAlumnos.findById("2026000101")).thenReturn(Optional.of(lucia(true)));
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
    void docenteDelPadronDePersonalSigueLaMismaLogicaQueElAlumno() {
        when(padronAlumnos.findById("2019000103")).thenReturn(Optional.empty());
        when(padronPersonal.findById("2019000103")).thenReturn(Optional.of(personal("2019000103", Cargo.DOCENTE, true)));
        when(usuarioRepository.findByCodigoUniversitario("2019000103")).thenReturn(Optional.empty());
        guardadoConId(9);

        service.registrar("2019000103", "71000105", "MiClave2026");

        ArgumentCaptor<Usuario> cu = ArgumentCaptor.forClass(Usuario.class);
        verify(usuarioRepository).saveAndFlush(cu.capture());
        assertThat(cu.getValue().getTipo()).isEqualTo(TipoUsuario.DOCENTE);
    }

    @Test
    void codigoQueNoEstaEnElPadronDa409() {
        when(padronAlumnos.findById("2026000999")).thenReturn(Optional.empty());
        when(padronPersonal.findById("2026000999")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.registrar("2026000999", "71000101", "MiClave2026"))
                .isInstanceOf(ReglaNegocioException.class)
                .hasFieldOrPropertyWithValue("codigo", "NO_FIGURA_EN_PADRON");
        verifyNoInteractions(usuarioRepository, eventos);
    }

    @Test
    void dniQueNoCoincideConElPadronDa409() {
        when(padronAlumnos.findById("2026000101")).thenReturn(Optional.of(lucia(true)));
        when(padronPersonal.findById("2026000101")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.registrar("2026000101", "70000002", "MiClave2026"))
                .isInstanceOf(ReglaNegocioException.class)
                .hasFieldOrPropertyWithValue("codigo", "NO_FIGURA_EN_PADRON");
        verifyNoInteractions(usuarioRepository, eventos);
    }

    @Test
    void alumnoNoMatriculadoDa409() {
        when(padronAlumnos.findById("2026000101")).thenReturn(Optional.of(lucia(false)));

        assertThatThrownBy(() -> service.registrar("2026000101", "71000101", "MiClave2026"))
                .isInstanceOf(ReglaNegocioException.class)
                .hasFieldOrPropertyWithValue("codigo", "NO_VIGENTE")
                .hasMessageContaining("alumno matriculado en el periodo 2026-II");
    }

    @Test
    void cuentaYaVerificadaDa409() {
        when(padronAlumnos.findById("2026000101")).thenReturn(Optional.of(lucia(true)));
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
        when(padronAlumnos.findById("2026000101")).thenReturn(Optional.of(lucia(true)));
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
        when(padronAlumnos.findById("2026000101")).thenReturn(Optional.of(lucia(true)));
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

    // ---------- Padrón de personal ----------

    private void soloEnPersonal(String codigo, Cargo cargo, boolean enActividad) {
        when(padronAlumnos.findById(codigo)).thenReturn(Optional.empty());
        when(padronPersonal.findById(codigo)).thenReturn(Optional.of(personal(codigo, cargo, enActividad)));
    }

    @Test
    void docenteQueYaNoLaboraDa409() {
        soloEnPersonal("2012000107", Cargo.DOCENTE, false);

        assertThatThrownBy(() -> service.registrar("2012000107", "71000105", "MiClave2026"))
                .hasFieldOrPropertyWithValue("codigo", "NO_VIGENTE")
                .hasMessageContaining("docente en actividad");
    }

    @Test
    void bibliotecarioNoPuedeRegistrarseSolo() {
        soloEnPersonal("2015000105", Cargo.BIBLIOTECARIO, true);

        assertThatThrownBy(() -> service.registrar("2015000105", "71000105", "MiClave2026"))
                .hasFieldOrPropertyWithValue("codigo", "SOLO_LECTORES")
                .hasMessageContaining("las da de alta la biblioteca");
        verifyNoInteractions(usuarioRepository, eventos);
    }

    @Test
    void administrativoNoPuedeRegistrarse() {
        soloEnPersonal("2016000106", Cargo.ADMINISTRATIVO, true);

        assertThatThrownBy(() -> service.registrar("2016000106", "71000105", "MiClave2026"))
                .hasFieldOrPropertyWithValue("codigo", "SOLO_LECTORES");
    }

    // ---------- Alta y activación de bibliotecarios ----------

    @Test
    void altaDeBibliotecarioCreaLaCuentaSinContrasenaConocidaYEnviaCodigoDeActivacion() {
        when(padronPersonal.findById("2015000105")).thenReturn(Optional.of(personal("2015000105", Cargo.BIBLIOTECARIO, true)));
        when(usuarioRepository.findByCodigoUniversitario("2015000105")).thenReturn(Optional.empty());
        guardadoConId(12);

        RegistroResponse r = service.altaBibliotecario("2015000105");

        assertThat(r.correo()).isEqualTo("ma***@unu.edu.pe");
        assertThat(r.minutosVigencia()).isEqualTo(24 * 60);
        ArgumentCaptor<Usuario> cu = ArgumentCaptor.forClass(Usuario.class);
        verify(usuarioRepository).saveAndFlush(cu.capture());
        assertThat(cu.getValue().getTipo()).isEqualTo(TipoUsuario.BIBLIOTECARIO);
        assertThat(cu.getValue().getCorreo()).isEqualTo("marco.quispe@unu.edu.pe");

        CodigoCuentaEvento e = eventoPublicado(CodigoCuentaEvento.class);
        assertThat(e.tipo()).isEqualTo("CODIGO_ACTIVACION");
        assertThat(e.routingKey()).isEqualTo("cuenta.codigo-activacion");
        Verificacion v = verificacionGuardada();
        assertThat(v.getProposito()).isEqualTo(Proposito.ACTIVACION);
        assertThat(v.getExpira()).isEqualTo(AHORA.plusHours(24));
        verify(eventos, never()).publishEvent(any(UsuarioEvento.class));   // aún no es una cuenta activa
    }

    @Test
    void altaDeAlguienQueNoEsBibliotecarioDa409() {
        when(padronPersonal.findById("2019000103")).thenReturn(Optional.of(personal("2019000103", Cargo.DOCENTE, true)));

        assertThatThrownBy(() -> service.altaBibliotecario("2019000103"))
                .hasFieldOrPropertyWithValue("codigo", "NO_FIGURA_EN_PADRON");
        verifyNoInteractions(usuarioRepository);
    }

    @Test
    void altaDeBibliotecarioQueYaTieneCuentaDa409() {
        when(padronPersonal.findById("2010000001")).thenReturn(Optional.of(personal("2010000001", Cargo.BIBLIOTECARIO, true)));
        when(usuarioRepository.findByCodigoUniversitario("2010000001")).thenReturn(Optional.of(cuenta(1)));
        when(verificacionRepository.findById(1)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.altaBibliotecario("2010000001"))
                .hasFieldOrPropertyWithValue("codigo", "YA_REGISTRADO");
    }

    @Test
    void activarCreaLaContrasenaAvisaEIniciaSesion() {
        Usuario marco = cuenta(12);
        marco.setTipo(TipoUsuario.BIBLIOTECARIO);
        Verificacion v = pendiente(12, Proposito.ACTIVACION, "864200");
        when(usuarioRepository.findByCodigoUniversitario("2015000105")).thenReturn(Optional.of(marco));
        when(verificacionRepository.findById(12)).thenReturn(Optional.of(v));

        service.activar("2015000105", "864200", "Marco2026x");

        verify(verificacionRepository).delete(v);
        assertThat(ENCODER.matches("Marco2026x", marco.getPassword())).isTrue();
        assertThat(eventoPublicado(UsuarioEvento.class).tipo()).isEqualTo("USUARIO_REGISTRADO");
        verify(authService).sesionPara(marco);
    }

    // El código de verificación de un registro no sirve para activar
    @Test
    void activarConCodigoDeRegistroNoSirve() {
        when(usuarioRepository.findByCodigoUniversitario("2026000101")).thenReturn(Optional.of(cuenta(9)));
        when(verificacionRepository.findById(9)).thenReturn(Optional.of(pendiente(9, Proposito.REGISTRO, "864200")));

        assertThatThrownBy(() -> service.activar("2026000101", "864200", "Marco2026x"))
                .hasFieldOrPropertyWithValue("codigo", "SIN_CODIGO_PENDIENTE");
    }

    @Test
    void reenviarAUnaCuentaPorActivarMandaOtroCodigoDeActivacion() {
        when(usuarioRepository.findByCodigoUniversitario("2015000105")).thenReturn(Optional.of(cuenta(12)));
        when(verificacionRepository.findById(12)).thenReturn(Optional.of(pendiente(12, Proposito.ACTIVACION, "864200")));

        assertThat(service.reenviarCodigo("2015000105").minutosVigencia()).isEqualTo(24 * 60);
        assertThat(eventoPublicado(CodigoCuentaEvento.class).tipo()).isEqualTo("CODIGO_ACTIVACION");
    }
}
