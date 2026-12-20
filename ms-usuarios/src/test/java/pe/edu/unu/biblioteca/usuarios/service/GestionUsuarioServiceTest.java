package pe.edu.unu.biblioteca.usuarios.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import pe.edu.unu.biblioteca.usuarios.dto.UsuarioResponse;
import pe.edu.unu.biblioteca.usuarios.entity.TipoUsuario;
import pe.edu.unu.biblioteca.usuarios.entity.Usuario;
import pe.edu.unu.biblioteca.usuarios.event.UsuarioEvento;
import pe.edu.unu.biblioteca.usuarios.exception.RecursoNoEncontradoException;
import pe.edu.unu.biblioteca.usuarios.exception.ReglaNegocioException;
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
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GestionUsuarioServiceTest {

    // Reloj fijo: 01/11/2026 10:00 en Lima
    static final Clock RELOJ = Clock.fixed(Instant.parse("2026-11-01T15:00:00Z"), ZoneId.of("America/Lima"));
    static final LocalDateTime AHORA = LocalDateTime.now(RELOJ);

    @Mock UsuarioRepository usuarioRepository;
    @Mock ApplicationEventPublisher eventos;

    GestionUsuarioService service;

    @BeforeEach
    void setUp() {
        service = new GestionUsuarioService(usuarioRepository, eventos, RELOJ);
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

    private UsuarioEvento eventoPublicado() {
        ArgumentCaptor<UsuarioEvento> c = ArgumentCaptor.forClass(UsuarioEvento.class);
        verify(eventos).publishEvent(c.capture());
        return c.getValue();
    }

    // ---------- Listar ----------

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

    // ---------- Activar / desactivar ----------
    // Rediseño: ya no existe RN08 aquí. ms-usuarios no pregunta a ms-prestamos; solo avisa por evento.

    // Antes daba 409 (RN08) o 503 si ms-prestamos no respondía; ahora no depende de ningún otro servicio
    @Test
    void desactivarUnLectorNoDependeDeMsPrestamos() {
        Usuario u = lector(6, TipoUsuario.ALUMNO);
        when(usuarioRepository.findById(6)).thenReturn(Optional.of(u));
        when(usuarioRepository.save(u)).thenReturn(u);

        UsuarioResponse r = service.cambiarEstado(6, false, 1);

        assertThat(r.estado()).isFalse();
        assertThat(u.getEstado()).isFalse();
        UsuarioEvento e = eventoPublicado();
        assertThat(e.tipo()).isEqualTo("USUARIO_DESACTIVADO");
        assertThat(e.activo()).isFalse();
    }

    @Test
    void activarPublicaUsuarioActualizado() {
        Usuario u = lector(8, TipoUsuario.ALUMNO);
        u.setEstado(false);
        when(usuarioRepository.findById(8)).thenReturn(Optional.of(u));
        when(usuarioRepository.save(u)).thenReturn(u);

        UsuarioResponse r = service.cambiarEstado(8, true, 1);

        assertThat(r.estado()).isTrue();
        assertThat(eventoPublicado().tipo()).isEqualTo("USUARIO_ACTUALIZADO");
    }

    // P4: con dos bibliotecarios activos, desactivar al otro está permitido
    @Test
    void conDosBibliotecariosActivosDesactivarAlOtroFunciona() {
        Usuario u = lector(10, TipoUsuario.BIBLIOTECARIO);
        when(usuarioRepository.findById(10)).thenReturn(Optional.of(u));
        when(usuarioRepository.findByTipoAndEstado(TipoUsuario.BIBLIOTECARIO, true))
                .thenReturn(List.of(lector(1, TipoUsuario.BIBLIOTECARIO), u));
        when(usuarioRepository.save(u)).thenReturn(u);

        assertThat(service.cambiarEstado(10, false, 1).estado()).isFalse();
    }

    @Test
    void bibliotecarioNoPuedeDesactivarseASiMismo() {
        Usuario u = lector(1, TipoUsuario.BIBLIOTECARIO);
        when(usuarioRepository.findById(1)).thenReturn(Optional.of(u));

        assertThatThrownBy(() -> service.cambiarEstado(1, false, 1))
                .isInstanceOf(ReglaNegocioException.class)
                .hasFieldOrPropertyWithValue("codigo", "NO_PUEDE_DESACTIVARSE");

        assertThat(u.getEstado()).isTrue();
        verifyNoInteractions(eventos);
    }

    // ---------- P4: bibliotecarios ----------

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
    void p4_desactivarUnBibliotecarioYaInactivoNoCuentaBibliotecarios() {
        Usuario inactivo = lector(10, TipoUsuario.BIBLIOTECARIO);
        inactivo.setEstado(false);
        when(usuarioRepository.findById(10)).thenReturn(Optional.of(inactivo));
        when(usuarioRepository.save(inactivo)).thenReturn(inactivo);

        assertThat(service.cambiarEstado(10, false, 1).estado()).isFalse();
        verify(usuarioRepository, never()).findByTipoAndEstado(any(), any());
    }

    @Test
    void cambiarEstadoDeUsuarioInexistenteDa404() {
        when(usuarioRepository.findById(99)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.cambiarEstado(99, false, 1))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .hasFieldOrPropertyWithValue("codigo", "USUARIO_NO_ENCONTRADO");
        verifyNoInteractions(eventos);
    }
}
