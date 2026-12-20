package pe.edu.unu.biblioteca.usuarios.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pe.edu.unu.biblioteca.usuarios.dto.UsuarioResponse;
import pe.edu.unu.biblioteca.usuarios.entity.TipoUsuario;
import pe.edu.unu.biblioteca.usuarios.entity.Usuario;
import pe.edu.unu.biblioteca.usuarios.exception.DatoInvalidoException;
import pe.edu.unu.biblioteca.usuarios.exception.RecursoNoEncontradoException;
import pe.edu.unu.biblioteca.usuarios.repository.UsuarioRepository;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UsuarioConsultaServiceTest {

    @Mock UsuarioRepository usuarioRepository;

    UsuarioConsultaService service;

    @BeforeEach
    void setUp() {
        service = new UsuarioConsultaService(usuarioRepository);
    }

    private Usuario ana() {
        Usuario u = new Usuario();
        u.setCodigo(2);
        u.setCodigoUniversitario("2021000002");
        u.setDni("70000002");
        u.setNombres("Ana");
        u.setApellidos("Ríos");
        u.setCorreo("ana.rios@gmail.com");
        u.setPassword("$2a$10$hash");
        u.setTipo(TipoUsuario.ALUMNO);
        return u;
    }

    @Test
    void idExistenteDevuelveRespuestaMapeada() {
        when(usuarioRepository.findById(2)).thenReturn(Optional.of(ana()));

        UsuarioResponse r = service.obtenerPorId(2);

        assertThat(r).isEqualTo(new UsuarioResponse(2, "2021000002", "70000002", "Ana", "Ríos",
                "ana.rios@gmail.com", "ALUMNO", true));
    }

    @Test
    void idInexistenteLanzaRecursoNoEncontrado() {
        when(usuarioRepository.findById(99)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.obtenerPorId(99))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .hasFieldOrPropertyWithValue("codigo", "USUARIO_NO_ENCONTRADO");
    }

    @Test
    void codigoDeNueveDigitosLanzaDatoInvalidoSinConsultarRepositorio() {
        assertThatThrownBy(() -> service.obtenerPorCodigo("202100000"))
                .isInstanceOf(DatoInvalidoException.class)
                .hasFieldOrPropertyWithValue("codigo", "CODIGO_INVALIDO");

        verifyNoInteractions(usuarioRepository);
    }
}
