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
import pe.edu.unu.biblioteca.usuarios.exception.ServicioNoDisponibleException;
import pe.edu.unu.biblioteca.usuarios.gateway.PrestamosGateway;
import pe.edu.unu.biblioteca.usuarios.repository.UsuarioRepository;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GestionUsuarioServiceTest {

    static final BCryptPasswordEncoder ENCODER = new BCryptPasswordEncoder();
    // Reloj fijo: 01/11/2026 10:00 en Lima
    static final Clock RELOJ = Clock.fixed(Instant.parse("2026-11-01T15:00:00Z"), ZoneId.of("America/Lima"));
    static final LocalDateTime AHORA = LocalDateTime.now(RELOJ);

    @Mock UsuarioRepository usuarioRepository;
    @Mock PrestamosGateway prestamosGateway;
    @Mock ApplicationEventPublisher eventos;

    final GeneradorPassword generadorPassword = new GeneradorPassword();
    GestionUsuarioService service;

    @BeforeEach
    void setUp() {
        service = new GestionUsuarioService(usuarioRepository, ENCODER, generadorPassword, prestamosGateway, eventos, RELOJ);
    }

    private UsuarioRequest request(String nombres, String correo) {
        return new UsuarioRequest("2026000099", "79999999", nombres, "Ríos", correo, TipoUsuario.ALUMNO);
    }

    // saveAndFlush devuelve la misma entidad con un id asignado
    private void guardadoSimulado() {
        when(usuarioRepository.saveAndFlush(any(Usuario.class))).thenAnswer(inv -> {
            Usuario u = inv.getArgument(0);
            if (u.getCodigo() == null) {
                u.setCodigo(9);
            }
            return u;
        });
    }

    private Usuario lector(int codigo, TipoUsuario tipo) {
        Usuario u = new Usuario();
        u.setCodigo(codigo);
        u.setCodigoUniversitario("202100000" + codigo);
        u.setDni("7000000" + codigo);
        u.setNombres("Jorge");
        u.setApellidos("Ruiz");
        u.setCorreo("jorge.ruiz@gmail.com");
        u.setTipo(tipo);
        u.setEstado(true);
        return u;
    }

    private Usuario guardado() {
        ArgumentCaptor<Usuario> captor = ArgumentCaptor.forClass(Usuario.class);
        verify(usuarioRepository).saveAndFlush(captor.capture());
        return captor.getValue();
    }

    // ---------- Registro ----------

    @Test
    void registrarGuardaHashYDevuelveContrasenaInicial() {
        guardadoSimulado();

        UsuarioCreadoResponse r = service.registrar(request("Ana", "ana@gmail.com"));

        assertThat(r.passwordInicial()).matches("^(?=.*[A-Za-z])(?=.*\\d).{10}$");
        Usuario u = guardado();
        assertThat(u.getPassword()).isNotEqualTo(r.passwordInicial());
        assertThat(ENCODER.matches(r.passwordInicial(), u.getPassword())).isTrue();
        assertThat(u.getDebeCambiarPassword()).isTrue();
        assertThat(u.getEstado()).isTrue();
        assertThat(u.getIntentosFallidos()).isZero();
        assertThat(r.usuario().usuCodigo()).isEqualTo(9);
        assertThat(r.usuario().estado()).isTrue();

        // Rediseño: el registro se avisa por evento (ms-prestamos guarda su copia del lector)
        UsuarioEvento e = eventoPublicado();
        assertThat(e.tipo()).isEqualTo("USUARIO_REGISTRADO");
        assertThat(e.routingKey()).isEqualTo("usuario.registrado");
        assertThat(e.usuCodigo()).isEqualTo(9);
        assertThat(e.correo()).isEqualTo("ana@gmail.com");
        assertThat(e.activo()).isTrue();
        assertThat(e.fecha()).isEqualTo(AHORA);
    }

    private UsuarioEvento eventoPublicado() {
        ArgumentCaptor<UsuarioEvento> c = ArgumentCaptor.forClass(UsuarioEvento.class);
        verify(eventos).publishEvent(c.capture());
        return c.getValue();
    }

    @Test
    void registrarNormalizaCorreoYNombres() {
        guardadoSimulado();

        UsuarioCreadoResponse r = service.registrar(request("  Ana   María ", "ANA@Gmail.COM "));

        Usuario u = guardado();
        assertThat(u.getNombres()).isEqualTo("Ana María");
        assertThat(u.getCorreo()).isEqualTo("ana@gmail.com");
        assertThat(r.usuario().nombres()).isEqualTo("Ana María");
        verify(usuarioRepository).existsByCorreo("ana@gmail.com");
    }

    @Test
    void nombresQueQuedanConUnaLetraDa400() {
        assertThatThrownBy(() -> service.registrar(request(" A ", "ana@gmail.com")))
                .isInstanceOf(DatoInvalidoException.class)
                .hasFieldOrPropertyWithValue("codigo", "NOMBRES_INVALIDOS");

        verifyNoInteractions(usuarioRepository);
    }

    @Test
    void apellidosQueQuedanConUnaLetraDa400() {
        UsuarioRequest req = new UsuarioRequest("2026000099", "79999999", "Ana", "  R ", "ana@gmail.com", TipoUsuario.ALUMNO);

        assertThatThrownBy(() -> service.registrar(req))
                .isInstanceOf(DatoInvalidoException.class)
                .hasFieldOrPropertyWithValue("codigo", "APELLIDOS_INVALIDOS");

        verifyNoInteractions(usuarioRepository);
    }

    @Test
    void cp14_dniDuplicadoDa409() {
        when(usuarioRepository.existsByDni("79999999")).thenReturn(true);

        assertThatThrownBy(() -> service.registrar(request("Ana", "ana@gmail.com")))
                .isInstanceOf(ReglaNegocioException.class)
                .hasFieldOrPropertyWithValue("codigo", "DNI_DUPLICADO")
                .hasMessage("DNI ya registrado");

        verify(usuarioRepository, never()).saveAndFlush(any());
    }

    @Test
    void codigoDuplicadoDa409() {
        when(usuarioRepository.existsByCodigoUniversitario("2026000099")).thenReturn(true);

        assertThatThrownBy(() -> service.registrar(request("Ana", "ana@gmail.com")))
                .isInstanceOf(ReglaNegocioException.class)
                .hasFieldOrPropertyWithValue("codigo", "CODIGO_DUPLICADO")
                .hasMessage("Código universitario ya registrado");   // CU-05: informa qué dato

        verify(usuarioRepository, never()).saveAndFlush(any());
    }

    @Test
    void correoDuplicadoDa409() {
        when(usuarioRepository.existsByCorreo("ana@gmail.com")).thenReturn(true);

        assertThatThrownBy(() -> service.registrar(request("Ana", "ana@gmail.com")))
                .isInstanceOf(ReglaNegocioException.class)
                .hasFieldOrPropertyWithValue("codigo", "CORREO_DUPLICADO")
                .hasMessage("Correo ya registrado");

        verify(usuarioRepository, never()).saveAndFlush(any());
    }

    @Test
    void cp23_correoPersonalSeAcepta() {
        guardadoSimulado();

        UsuarioCreadoResponse r = service.registrar(request("Ana", "lector@gmail.com"));

        assertThat(r.usuario().correo()).isEqualTo("lector@gmail.com");
    }

    @Test
    void violacionDeIntegridadEnLaBdDa409ConMensajeDeRespaldo() {
        when(usuarioRepository.saveAndFlush(any(Usuario.class))).thenThrow(new DataIntegrityViolationException("uk"));

        assertThatThrownBy(() -> service.registrar(request("Ana", "ana@gmail.com")))
                .isInstanceOf(ReglaNegocioException.class)
                .hasFieldOrPropertyWithValue("codigo", "DATO_DUPLICADO")
                .hasMessage("No se pudo guardar: el código, el DNI o el correo ya están registrados, o algún dato no cumple el formato");
    }

    // ---------- Listar y editar ----------

    @Test
    void listarConTextoVacioBuscaSinFiltroDeTexto() {
        when(usuarioRepository.buscar(TipoUsuario.ALUMNO, null)).thenReturn(List.of(lector(6, TipoUsuario.ALUMNO)));

        List<UsuarioResponse> r = service.listar(TipoUsuario.ALUMNO, "   ");

        assertThat(r).extracting(UsuarioResponse::usuCodigo).containsExactly(6);
    }

    @Test
    void listarRecortaElTexto() {
        when(usuarioRepository.buscar(null, "rios")).thenReturn(List.of());

        assertThat(service.listar(null, "  rios ")).isEmpty();
    }

    @Test
    void actualizarExcluyeAlPropioUsuarioEnDuplicados() {
        Usuario u = lector(6, TipoUsuario.ALUMNO);
        when(usuarioRepository.findById(6)).thenReturn(Optional.of(u));
        guardadoSimulado();
        UsuarioRequest req = new UsuarioRequest("2021000006", "70000006", "Jorge  Luis", "Ruiz", "Jorge.Ruiz@gmail.com",
                TipoUsuario.ALUMNO);

        UsuarioResponse r = service.actualizar(6, req, 1);

        verify(usuarioRepository).existsByCodigoUniversitarioAndCodigoNot("2021000006", 6);
        verify(usuarioRepository).existsByDniAndCodigoNot("70000006", 6);
        verify(usuarioRepository).existsByCorreoAndCodigoNot("jorge.ruiz@gmail.com", 6);
        verify(usuarioRepository, never()).existsByDni(anyString());
        assertThat(r.nombres()).isEqualTo("Jorge Luis");
        assertThat(r.correo()).isEqualTo("jorge.ruiz@gmail.com");
        UsuarioEvento e = eventoPublicado();
        assertThat(e.tipo()).isEqualTo("USUARIO_ACTUALIZADO");
        assertThat(e.correo()).isEqualTo("jorge.ruiz@gmail.com");
    }

    @Test
    void actualizarConDniDeOtroUsuarioDa409() {
        when(usuarioRepository.findById(6)).thenReturn(Optional.of(lector(6, TipoUsuario.ALUMNO)));
        when(usuarioRepository.existsByDniAndCodigoNot("70000002", 6)).thenReturn(true);
        UsuarioRequest req = new UsuarioRequest("2021000006", "70000002", "Jorge", "Ruiz", "jorge.ruiz@gmail.com",
                TipoUsuario.ALUMNO);

        assertThatThrownBy(() -> service.actualizar(6, req, 1))
                .isInstanceOf(ReglaNegocioException.class)
                .hasFieldOrPropertyWithValue("codigo", "DNI_DUPLICADO");

        verify(usuarioRepository, never()).saveAndFlush(any());
    }

    @Test
    void actualizarUsuarioInexistenteDa404() {
        when(usuarioRepository.findById(99)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.actualizar(99, request("Ana", "ana@gmail.com"), 1))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .hasFieldOrPropertyWithValue("codigo", "USUARIO_NO_ENCONTRADO");
    }

    // ---------- Activar / desactivar (RN08) ----------

    @Test
    void rn08_noDesactivaLectorConPrestamosActivos() {
        Usuario u = lector(4, TipoUsuario.ALUMNO);
        when(usuarioRepository.findById(4)).thenReturn(Optional.of(u));
        when(prestamosGateway.pendientes(4)).thenReturn(new PendientesDto(4, 3, 0));

        assertThatThrownBy(() -> service.cambiarEstado(4, false, 1))
                .isInstanceOf(ReglaNegocioException.class)
                .hasFieldOrPropertyWithValue("codigo", "RN08")
                .hasMessageContaining("3 préstamo(s)");

        assertThat(u.getEstado()).isTrue();
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void rn08_noDesactivaLectorConReservaPendiente() {
        Usuario u = lector(2, TipoUsuario.ALUMNO);
        when(usuarioRepository.findById(2)).thenReturn(Optional.of(u));
        when(prestamosGateway.pendientes(2)).thenReturn(new PendientesDto(2, 0, 1));

        assertThatThrownBy(() -> service.cambiarEstado(2, false, 1))
                .isInstanceOf(ReglaNegocioException.class)
                .hasFieldOrPropertyWithValue("codigo", "RN08")
                .hasMessageContaining("1 reserva(s)");

        assertThat(u.getEstado()).isTrue();
    }

    @Test
    void desactivaLectorSinPendientes() {
        Usuario u = lector(6, TipoUsuario.ALUMNO);
        when(usuarioRepository.findById(6)).thenReturn(Optional.of(u));
        when(prestamosGateway.pendientes(6)).thenReturn(new PendientesDto(6, 0, 0));
        when(usuarioRepository.save(u)).thenReturn(u);

        UsuarioResponse r = service.cambiarEstado(6, false, 1);

        assertThat(r.estado()).isFalse();
        assertThat(u.getEstado()).isFalse();
        UsuarioEvento e = eventoPublicado();
        assertThat(e.tipo()).isEqualTo("USUARIO_DESACTIVADO");
        assertThat(e.activo()).isFalse();
    }

    @Test
    void msPrestamosCaidoNoDesactivaYDa503() {
        Usuario u = lector(6, TipoUsuario.ALUMNO);
        when(usuarioRepository.findById(6)).thenReturn(Optional.of(u));
        when(prestamosGateway.pendientes(6)).thenThrow(new ServicioNoDisponibleException("ms-prestamos no responde"));

        assertThatThrownBy(() -> service.cambiarEstado(6, false, 1))
                .isInstanceOf(ServicioNoDisponibleException.class);

        assertThat(u.getEstado()).isTrue();
        verify(usuarioRepository, never()).save(any());
        verifyNoInteractions(eventos);   // si no se guardó, no se avisa
    }

    @Test
    void activarNoConsultaAMsPrestamos() {
        Usuario u = lector(8, TipoUsuario.ALUMNO);
        u.setEstado(false);
        when(usuarioRepository.findById(8)).thenReturn(Optional.of(u));
        when(usuarioRepository.save(u)).thenReturn(u);

        UsuarioResponse r = service.cambiarEstado(8, true, 1);

        assertThat(r.estado()).isTrue();
        verifyNoInteractions(prestamosGateway);
        assertThat(eventoPublicado().tipo()).isEqualTo("USUARIO_ACTUALIZADO");
    }

    // P4: con dos bibliotecarios activos, desactivar al otro está permitido (y no consulta a ms-prestamos)
    @Test
    void conDosBibliotecariosActivosDesactivarAlOtroFunciona() {
        Usuario u = lector(10, TipoUsuario.BIBLIOTECARIO);
        when(usuarioRepository.findById(10)).thenReturn(Optional.of(u));
        when(usuarioRepository.findByTipoAndEstado(TipoUsuario.BIBLIOTECARIO, true))
                .thenReturn(List.of(lector(1, TipoUsuario.BIBLIOTECARIO), u));
        when(usuarioRepository.save(u)).thenReturn(u);

        assertThat(service.cambiarEstado(10, false, 1).estado()).isFalse();
        verifyNoInteractions(prestamosGateway);
    }

    @Test
    void bibliotecarioNoPuedeDesactivarseASiMismo() {
        Usuario u = lector(1, TipoUsuario.BIBLIOTECARIO);
        when(usuarioRepository.findById(1)).thenReturn(Optional.of(u));

        assertThatThrownBy(() -> service.cambiarEstado(1, false, 1))
                .isInstanceOf(ReglaNegocioException.class)
                .hasFieldOrPropertyWithValue("codigo", "NO_PUEDE_DESACTIVARSE");

        assertThat(u.getEstado()).isTrue();
        verifyNoInteractions(prestamosGateway);
    }

    // ---------- P4: bibliotecarios ----------

    @Test
    void p4_registrarBibliotecarioConContrasenaInicial() {
        guardadoSimulado();
        UsuarioRequest req = new UsuarioRequest("2010000009", "70000009", "Carmen", "Díaz", "carmen.diaz@gmail.com",
                TipoUsuario.BIBLIOTECARIO);

        UsuarioCreadoResponse r = service.registrar(req);

        Usuario u = guardado();
        assertThat(u.getTipo()).isEqualTo(TipoUsuario.BIBLIOTECARIO);
        assertThat(u.getDebeCambiarPassword()).isTrue();
        assertThat(r.usuario().tipo()).isEqualTo("BIBLIOTECARIO");
        assertThat(ENCODER.matches(r.passwordInicial(), u.getPassword())).isTrue();
    }

    @Test
    void p4_noPuedeCambiarSuPropioTipo() {
        Usuario yo = lector(1, TipoUsuario.BIBLIOTECARIO);
        when(usuarioRepository.findById(1)).thenReturn(Optional.of(yo));
        UsuarioRequest req = new UsuarioRequest("2010000001", "70000001", "Rosa", "Vela", "rosa.vela@gmail.com",
                TipoUsuario.DOCENTE);

        assertThatThrownBy(() -> service.actualizar(1, req, 1))
                .isInstanceOf(ReglaNegocioException.class)
                .hasFieldOrPropertyWithValue("codigo", "NO_PUEDE_CAMBIAR_SU_TIPO");

        assertThat(yo.getTipo()).isEqualTo(TipoUsuario.BIBLIOTECARIO);
        verify(usuarioRepository, never()).saveAndFlush(any());
    }

    @Test
    void p4_editarseASiMismoSinCambiarElTipoFunciona() {
        Usuario yo = lector(1, TipoUsuario.BIBLIOTECARIO);
        when(usuarioRepository.findById(1)).thenReturn(Optional.of(yo));
        guardadoSimulado();
        UsuarioRequest req = new UsuarioRequest("2010000001", "70000001", "Rosa María", "Vela", "rosa.vela@gmail.com",
                TipoUsuario.BIBLIOTECARIO);

        assertThat(service.actualizar(1, req, 1).nombres()).isEqualTo("Rosa María");
        verifyNoInteractions(prestamosGateway);
    }

    @Test
    void p4_cambiarDeTipoAOtroBibliotecarioConOtroActivoFunciona() {
        Usuario otro = lector(10, TipoUsuario.BIBLIOTECARIO);
        when(usuarioRepository.findById(10)).thenReturn(Optional.of(otro));
        when(prestamosGateway.pendientes(10)).thenReturn(new PendientesDto(10, 0, 0));
        when(usuarioRepository.findByTipoAndEstado(TipoUsuario.BIBLIOTECARIO, true))
                .thenReturn(List.of(lector(1, TipoUsuario.BIBLIOTECARIO), otro));
        guardadoSimulado();
        UsuarioRequest req = new UsuarioRequest("2021000010", "70000010", "Jorge", "Ruiz", "jorge.ruiz@gmail.com",
                TipoUsuario.DOCENTE);

        assertThat(service.actualizar(10, req, 1).tipo()).isEqualTo("DOCENTE");
    }

    @Test
    void p4_bibliotecarioConPendientesNoDejaDeSerlo_RN08() {
        Usuario otro = lector(10, TipoUsuario.BIBLIOTECARIO);
        when(usuarioRepository.findById(10)).thenReturn(Optional.of(otro));
        when(prestamosGateway.pendientes(10)).thenReturn(new PendientesDto(10, 1, 0));
        UsuarioRequest req = new UsuarioRequest("2021000010", "70000010", "Jorge", "Ruiz", "jorge.ruiz@gmail.com",
                TipoUsuario.ALUMNO);

        assertThatThrownBy(() -> service.actualizar(10, req, 1))
                .isInstanceOf(ReglaNegocioException.class)
                .hasFieldOrPropertyWithValue("codigo", "RN08")
                .hasMessageContaining("No se puede cambiar el tipo");

        assertThat(otro.getTipo()).isEqualTo(TipoUsuario.BIBLIOTECARIO);
    }

    // Por la API no se llega aquí en orden (quien actúa es un bibliotecario activo que no puede desactivarse ni
    // cambiar su tipo); sí con dos bibliotecarios que se desactivan uno al otro a la vez: la consulta con
    // FOR UPDATE hace que la segunda transacción vea solo al que va a desactivar.
    @Test
    void p4_desactivarAlUltimoBibliotecarioActivoDa409() {
        Usuario ultimo = lector(10, TipoUsuario.BIBLIOTECARIO);
        when(usuarioRepository.findById(10)).thenReturn(Optional.of(ultimo));
        when(usuarioRepository.findByTipoAndEstado(TipoUsuario.BIBLIOTECARIO, true)).thenReturn(List.of(ultimo));

        assertThatThrownBy(() -> service.cambiarEstado(10, false, 1))
                .isInstanceOf(ReglaNegocioException.class)
                .hasFieldOrPropertyWithValue("codigo", "ULTIMO_BIBLIOTECARIO")
                .hasMessage("Debe quedar al menos un bibliotecario activo");

        assertThat(ultimo.getEstado()).isTrue();
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void p4_cambiarElTipoDelUltimoBibliotecarioActivoDa409() {
        Usuario ultimo = lector(10, TipoUsuario.BIBLIOTECARIO);
        when(usuarioRepository.findById(10)).thenReturn(Optional.of(ultimo));
        when(prestamosGateway.pendientes(10)).thenReturn(new PendientesDto(10, 0, 0));
        when(usuarioRepository.findByTipoAndEstado(TipoUsuario.BIBLIOTECARIO, true)).thenReturn(List.of(ultimo));
        UsuarioRequest req = new UsuarioRequest("2021000010", "70000010", "Jorge", "Ruiz", "jorge.ruiz@gmail.com",
                TipoUsuario.ALUMNO);

        assertThatThrownBy(() -> service.actualizar(10, req, 1))
                .isInstanceOf(ReglaNegocioException.class)
                .hasFieldOrPropertyWithValue("codigo", "ULTIMO_BIBLIOTECARIO");

        assertThat(ultimo.getTipo()).isEqualTo(TipoUsuario.BIBLIOTECARIO);
    }

    @Test
    void p4_desactivarUnBibliotecarioYaInactivoNoCuentaBibliotecarios() {
        Usuario inactivo = lector(10, TipoUsuario.BIBLIOTECARIO);
        inactivo.setEstado(false);
        when(usuarioRepository.findById(10)).thenReturn(Optional.of(inactivo));
        when(usuarioRepository.save(inactivo)).thenReturn(inactivo);

        assertThat(service.cambiarEstado(10, false, 1).estado()).isFalse();
        verify(usuarioRepository, never()).findByTipoAndEstado(any(), any());
    }

    // ---------- P4: restablecer contraseña ----------

    @Test
    void p4_restablecerGeneraContrasenaNuevaYDesbloquea() {
        Usuario ana = lector(2, TipoUsuario.ALUMNO);
        String hashAnterior = ENCODER.encode("Clave2026");
        ana.setPassword(hashAnterior);
        ana.setDebeCambiarPassword(false);
        ana.setIntentosFallidos(5);
        ana.setBloqueadoHasta(AHORA.plusMinutes(10));
        when(usuarioRepository.findById(2)).thenReturn(Optional.of(ana));

        RestablecerPasswordResponse r = service.restablecerPassword(2, 1);

        verify(usuarioRepository).save(ana);
        assertThat(r.usuCodigo()).isEqualTo(2);
        assertThat(r.passwordTemporal()).matches("^(?=.*[A-Za-z])(?=.*\\d).{10}$");
        assertThat(r.cuentaDesbloqueada()).isTrue();
        assertThat(ana.getPassword()).isNotEqualTo(hashAnterior).isNotEqualTo(r.passwordTemporal());   // solo el hash
        assertThat(ENCODER.matches(r.passwordTemporal(), ana.getPassword())).isTrue();
        assertThat(ENCODER.matches("Clave2026", ana.getPassword())).isFalse();
        assertThat(ana.getDebeCambiarPassword()).isTrue();
        assertThat(ana.getIntentosFallidos()).isZero();
        assertThat(ana.getBloqueadoHasta()).isNull();
    }

    @Test
    void p4_restablecerSinBloqueoInformaQueNoEstabaBloqueada() {
        Usuario ana = lector(2, TipoUsuario.ALUMNO);
        ana.setBloqueadoHasta(AHORA.minusMinutes(1));   // bloqueo ya vencido
        when(usuarioRepository.findById(2)).thenReturn(Optional.of(ana));

        assertThat(service.restablecerPassword(2, 1).cuentaDesbloqueada()).isFalse();
    }

    @Test
    void p4_restablecerLaPropiaContrasenaDa409() {
        assertThatThrownBy(() -> service.restablecerPassword(1, 1))
                .isInstanceOf(ReglaNegocioException.class)
                .hasFieldOrPropertyWithValue("codigo", "USAR_CAMBIAR_PASSWORD")
                .hasMessage("Para tu propia cuenta usa Cambiar contraseña");

        verifyNoInteractions(usuarioRepository);
    }

    @Test
    void p4_restablecerUnUsuarioInactivoDa409() {
        Usuario pedro = lector(8, TipoUsuario.ALUMNO);
        pedro.setEstado(false);
        when(usuarioRepository.findById(8)).thenReturn(Optional.of(pedro));

        assertThatThrownBy(() -> service.restablecerPassword(8, 1))
                .isInstanceOf(ReglaNegocioException.class)
                .hasFieldOrPropertyWithValue("codigo", "USUARIO_INACTIVO");

        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void p4_restablecerUsuarioInexistenteDa404() {
        when(usuarioRepository.findById(99)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.restablecerPassword(99, 1))
                .isInstanceOf(RecursoNoEncontradoException.class);
    }

    @Test
    void generadorProduceContrasenasDistintas() {
        String a = generadorPassword.generar();
        String b = generadorPassword.generar();

        assertThat(a).isNotEqualTo(b);
        assertThat(a).matches("^(?=.*[A-Za-z])(?=.*\\d).{10}$");
    }
}
