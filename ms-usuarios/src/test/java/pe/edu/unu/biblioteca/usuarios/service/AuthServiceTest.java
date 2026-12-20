package pe.edu.unu.biblioteca.usuarios.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import pe.edu.unu.biblioteca.usuarios.dto.LoginResponse;
import pe.edu.unu.biblioteca.usuarios.entity.TipoUsuario;
import pe.edu.unu.biblioteca.usuarios.entity.Usuario;
import pe.edu.unu.biblioteca.usuarios.exception.AccesoDenegadoException;
import pe.edu.unu.biblioteca.usuarios.exception.DatoInvalidoException;
import pe.edu.unu.biblioteca.usuarios.exception.NoAutenticadoException;
import pe.edu.unu.biblioteca.usuarios.entity.Verificacion;
import pe.edu.unu.biblioteca.usuarios.repository.UsuarioRepository;
import pe.edu.unu.biblioteca.usuarios.repository.VerificacionRepository;

import java.time.*;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    static final ZoneId LIMA = ZoneId.of("America/Lima");
    static final LocalDateTime AHORA = LocalDateTime.of(2026, 10, 10, 10, 0);
    final Clock clock = Clock.fixed(AHORA.atZone(LIMA).toInstant(), LIMA);

    static final BCryptPasswordEncoder ENCODER = new BCryptPasswordEncoder();
    static final String CLAVE = "Clave2026";
    static final String HASH = ENCODER.encode(CLAVE);

    @Mock UsuarioRepository usuarioRepository;
    @Mock JwtService jwtService;
    @Mock VerificacionRepository verificacionRepository;

    AuthService service;

    @BeforeEach
    void setUp() {
        service = new AuthService(usuarioRepository, verificacionRepository, ENCODER, jwtService, clock, 5, 15);
    }

    private Usuario usuario(int codigo, TipoUsuario tipo) {
        Usuario u = new Usuario();
        u.setCodigo(codigo);
        u.setCodigoUniversitario("202100000" + codigo);
        u.setDni("7000000" + codigo);
        u.setNombres("Ana");
        u.setApellidos("Ríos");
        u.setCorreo("ana.rios@gmail.com");
        u.setPassword(HASH);
        u.setTipo(tipo);
        u.setDebeCambiarPassword(false);
        return u;
    }

    private void existe(Usuario u) {
        when(usuarioRepository.findByCorreo(u.getCorreo())).thenReturn(Optional.of(u));
    }

    private void tokenSimulado() {
        when(jwtService.generar(any())).thenReturn("token-jwt");
        when(jwtService.segundosDeVigencia()).thenReturn(28800L);
    }

    @Test
    void loginCorrectoReiniciaIntentosYDevuelveToken() {
        Usuario u = usuario(2, TipoUsuario.ALUMNO);
        u.setIntentosFallidos(3);
        existe(u);
        tokenSimulado();

        LoginResponse r = service.login(" ana.rios@gmail.com ", CLAVE);

        assertThat(u.getIntentosFallidos()).isZero();
        assertThat(r.token()).isEqualTo("token-jwt");
        assertThat(r.tipoToken()).isEqualTo("Bearer");
        assertThat(r.expiraEnSegundos()).isEqualTo(28800L);
        assertThat(r.usuCodigo()).isEqualTo(2);
        assertThat(r.nombre()).isEqualTo("Ana Ríos");
        assertThat(r.rol()).isEqualTo("ALUMNO");
        assertThat(r.debeCambiarPassword()).isFalse();
        verify(usuarioRepository).save(u);
    }

    @Test
    void correoInexistenteDaMensajeGenerico() {
        when(usuarioRepository.findByCorreo("nadie@gmail.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.login("nadie@gmail.com", CLAVE))
                .isInstanceOf(NoAutenticadoException.class)
                .hasMessage("Correo o contraseña incorrectos")
                .satisfies(e -> assertThat(((NoAutenticadoException) e).getStatus().value()).isEqualTo(401));
    }

    @Test
    void passwordIncorrectaSumaUnIntento() {
        Usuario u = usuario(2, TipoUsuario.ALUMNO);
        existe(u);

        assertThatThrownBy(() -> service.login(u.getCorreo(), "Otra2026"))
                .isInstanceOf(NoAutenticadoException.class)
                .hasMessage("Correo o contraseña incorrectos");

        assertThat(u.getIntentosFallidos()).isEqualTo(1);
        assertThat(u.getBloqueadoHasta()).isNull();
        verify(usuarioRepository).save(u);
        verifyNoInteractions(jwtService);
    }

    @Test
    void quintoIntentoFallidoBloquea15Minutos() {
        Usuario u = usuario(2, TipoUsuario.ALUMNO);
        u.setIntentosFallidos(4);
        existe(u);

        assertThatThrownBy(() -> service.login(u.getCorreo(), "Otra2026"))
                .isInstanceOf(NoAutenticadoException.class);

        assertThat(u.getIntentosFallidos()).isEqualTo(5);
        assertThat(u.getBloqueadoHasta()).isEqualTo(LocalDateTime.of(2026, 10, 10, 10, 15));
        verify(usuarioRepository).save(u);
    }

    @Test
    void cuentaBloqueadaRechazaInclusoConPasswordCorrecta() {
        Usuario u = usuario(2, TipoUsuario.ALUMNO);
        u.setIntentosFallidos(5);
        u.setBloqueadoHasta(LocalDateTime.of(2026, 10, 10, 10, 5));
        existe(u);

        assertThatThrownBy(() -> service.login(u.getCorreo(), CLAVE))
                .isInstanceOf(NoAutenticadoException.class)
                .hasFieldOrPropertyWithValue("codigo", "CUENTA_BLOQUEADA")
                .hasMessageContaining("10:05");

        verify(usuarioRepository, never()).save(any());
        verifyNoInteractions(jwtService);
    }

    @Test
    void bloqueoVencidoPermiteIngresar() {
        Usuario u = usuario(2, TipoUsuario.ALUMNO);
        u.setIntentosFallidos(5);
        u.setBloqueadoHasta(LocalDateTime.of(2026, 10, 10, 9, 55));
        existe(u);
        tokenSimulado();

        LoginResponse r = service.login(u.getCorreo(), CLAVE);

        assertThat(r.token()).isEqualTo("token-jwt");
        assertThat(u.getIntentosFallidos()).isZero();
        assertThat(u.getBloqueadoHasta()).isNull();
    }

    @Test
    void usuarioInactivoConPasswordCorrectaDa403() {
        Usuario u = usuario(8, TipoUsuario.ALUMNO);
        u.setEstado(false);
        existe(u);

        assertThatThrownBy(() -> service.login(u.getCorreo(), CLAVE))
                .isInstanceOf(AccesoDenegadoException.class)
                .hasFieldOrPropertyWithValue("codigo", "CUENTA_DESACTIVADA")
                .hasMessageContaining("desactivada");   // CU-01

        verifyNoInteractions(jwtService);
    }

    // Actividad CU-01, paso 3: el estado se revisa antes de comparar la contraseña
    @Test
    void usuarioInactivoConPasswordIncorrectaTambienDa403SinSumarIntentos() {
        Usuario u = usuario(8, TipoUsuario.ALUMNO);
        u.setEstado(false);
        existe(u);

        assertThatThrownBy(() -> service.login(u.getCorreo(), "Incorrecta1"))
                .isInstanceOf(AccesoDenegadoException.class)
                .hasFieldOrPropertyWithValue("codigo", "CUENTA_DESACTIVADA");

        assertThat(u.getIntentosFallidos()).isZero();
        verify(usuarioRepository, never()).save(any());
        verifyNoInteractions(jwtService);
    }

    @Test
    void primerIngresoIndicaQueDebeCambiarPassword() {
        Usuario u = usuario(7, TipoUsuario.DOCENTE);
        u.setDebeCambiarPassword(true);
        existe(u);
        tokenSimulado();

        LoginResponse r = service.login(u.getCorreo(), CLAVE);

        assertThat(r.usuCodigo()).isEqualTo(7);
        assertThat(r.rol()).isEqualTo("DOCENTE");
        assertThat(r.debeCambiarPassword()).isTrue();
    }

    @Test
    void cambiarPasswordGuardaHashYQuitaPrimerIngreso() {
        Usuario u = usuario(7, TipoUsuario.DOCENTE);
        u.setDebeCambiarPassword(true);
        when(usuarioRepository.findById(7)).thenReturn(Optional.of(u));

        service.cambiarPassword(7, CLAVE, "Nueva2026x");

        assertThat(u.getPassword()).isNotEqualTo("Nueva2026x");
        assertThat(ENCODER.matches("Nueva2026x", u.getPassword())).isTrue();
        assertThat(u.getDebeCambiarPassword()).isFalse();
        verify(usuarioRepository).save(u);
    }

    @Test
    void cambiarPasswordConActualIncorrectaDa400() {
        Usuario u = usuario(7, TipoUsuario.DOCENTE);
        when(usuarioRepository.findById(7)).thenReturn(Optional.of(u));

        assertThatThrownBy(() -> service.cambiarPassword(7, "Otra2026", "Nueva2026x"))
                .isInstanceOf(DatoInvalidoException.class)
                .hasFieldOrPropertyWithValue("codigo", "PASSWORD_ACTUAL_INCORRECTA");

        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void nuevaIgualALaActualDa400() {
        Usuario u = usuario(7, TipoUsuario.DOCENTE);
        when(usuarioRepository.findById(7)).thenReturn(Optional.of(u));

        assertThatThrownBy(() -> service.cambiarPassword(7, CLAVE, CLAVE))
                .isInstanceOf(DatoInvalidoException.class)
                .hasFieldOrPropertyWithValue("codigo", "PASSWORD_REPETIDA");

        verify(usuarioRepository, never()).save(any());
    }

    // Fase 3: registro por cuenta propia sin el código del correo institucional => sin sesión
    @Test
    void cuentaSinVerificarConPasswordCorrectaDa403() {
        Usuario u = usuario(9, TipoUsuario.ALUMNO);
        existe(u);
        Verificacion v = new Verificacion();
        v.setUsuCodigo(9);
        v.setProposito(Verificacion.Proposito.REGISTRO);
        when(verificacionRepository.findById(9)).thenReturn(Optional.of(v));

        assertThatThrownBy(() -> service.login("ana.rios@gmail.com", CLAVE))
                .isInstanceOf(AccesoDenegadoException.class)
                .hasFieldOrPropertyWithValue("codigo", "CUENTA_NO_VERIFICADA");

        verifyNoInteractions(jwtService);
    }

    // Un código de RECUPERACIÓN pendiente no impide ingresar (quizá recordó la contraseña)
    @Test
    void recuperacionPendienteNoImpideIngresar() {
        Usuario u = usuario(2, TipoUsuario.ALUMNO);
        existe(u);
        tokenSimulado();
        Verificacion v = new Verificacion();
        v.setUsuCodigo(2);
        v.setProposito(Verificacion.Proposito.RECUPERACION);
        when(verificacionRepository.findById(2)).thenReturn(Optional.of(v));

        assertThat(service.login("ana.rios@gmail.com", CLAVE).token()).isEqualTo("token-jwt");
    }
}
