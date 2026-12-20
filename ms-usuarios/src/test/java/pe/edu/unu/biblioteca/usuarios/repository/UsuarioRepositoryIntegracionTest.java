package pe.edu.unu.biblioteca.usuarios.repository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import pe.edu.unu.biblioteca.usuarios.entity.Padron;
import pe.edu.unu.biblioteca.usuarios.entity.TipoUsuario;
import pe.edu.unu.biblioteca.usuarios.entity.Usuario;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

// Usa la BD real de Docker (mysql-usuarios); solo lee datos
@SpringBootTest
class UsuarioRepositoryIntegracionTest {

    @Autowired UsuarioRepository usuarioRepository;
    @Autowired PadronRepository padronRepository;

    @Test
    void cargaLosDatosDePrueba() {
        assertThat(usuarioRepository.count()).isEqualTo(8);
    }

    @Test
    void buscaPorCorreoSinImportarMayusculas() {
        assertThat(usuarioRepository.findByCorreo("ANA.RIOS@GMAIL.COM"))
                .get().extracting(Usuario::getCodigo).isEqualTo(2);
    }

    @Test
    void buscaPorCodigoUniversitario() {
        Usuario u = usuarioRepository.findByCodigoUniversitario("2020000007").orElseThrow();
        assertThat(u.getCodigo()).isEqualTo(7);
        assertThat(u.getTipo()).isEqualTo(TipoUsuario.DOCENTE);
        assertThat(u.getDebeCambiarPassword()).isTrue();
    }

    @Test
    void usuarioInactivoSeMapeaComoFalse() {
        assertThat(usuarioRepository.findById(8).orElseThrow().getEstado()).isFalse();
    }

    @Test
    void buscarPorTipoYTexto() {
        assertThat(usuarioRepository.buscar(TipoUsuario.ALUMNO, null)).hasSize(5);

        // La collation utf8mb4_0900_ai_ci ignora tildes: "rios" encuentra a "Ríos"
        List<Usuario> encontrados = usuarioRepository.buscar(null, "rios");
        assertThat(encontrados).extracting(Usuario::getCodigo).containsExactly(2);
    }

    // Fase 3: el padrón de la UNU (migración V2) contra el que se valida el autorregistro
    @Test
    void padronTraeAlumnosYDocentesConSuCorreoInstitucional() {
        Padron lucia = padronRepository.findById("2026000101").orElseThrow();
        assertThat(lucia.getDni()).isEqualTo("71000101");
        assertThat(lucia.getTipo()).isEqualTo(TipoUsuario.ALUMNO);
        assertThat(lucia.getCorreoInstitucional()).endsWith("@unu.edu.pe");
        assertThat(lucia.getVigente()).isTrue();

        assertThat(padronRepository.findById("2019000103").orElseThrow().getTipo()).isEqualTo(TipoUsuario.DOCENTE);
        assertThat(padronRepository.findById("2018000104").orElseThrow().getVigente()).isFalse();
    }
}
