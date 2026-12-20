package pe.edu.unu.biblioteca.prestamos.lector;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.jwt.Jwt;
import pe.edu.unu.biblioteca.prestamos.entity.Lector;
import pe.edu.unu.biblioteca.prestamos.exception.RecursoNoEncontradoException;
import pe.edu.unu.biblioteca.prestamos.repository.LectorRepository;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LectorServiceTest {

    // 20/12/2026 10:00 en Lima = 15:00 UTC
    static final LocalDateTime COPIA = LocalDateTime.of(2026, 12, 20, 10, 0, 0);
    static final Instant ANTES = Instant.parse("2026-12-20T14:00:00Z");     // 09:00 Lima
    static final Instant DESPUES = Instant.parse("2026-12-20T16:00:00Z");   // 11:00 Lima

    @Mock LectorRepository repositorio;
    LectorService service;

    @BeforeEach
    void setUp() {
        service = new LectorService(repositorio);
    }

    private static Lector copia(boolean activo) {
        Lector l = new Lector();
        l.setUsuCodigo(2);
        l.setCodigoUniversitario("2021000002");
        l.setDni("70000002");
        l.setNombres("Ana");
        l.setApellidos("Ríos");
        l.setCorreo("ana.rios@gmail.com");
        l.setTipo("ALUMNO");
        l.setActivo(activo);
        l.setActualizadoEn(COPIA);
        return l;
    }

    private static UsuarioEventoRecibido evento(String tipo, LocalDateTime fecha, String correo, boolean activo) {
        return new UsuarioEventoRecibido("e1", tipo, fecha, 2, "2021000002", "70000002", "Ana", "Ríos",
                correo, "ALUMNO", activo);
    }

    private static Jwt token(int usuCodigo, Instant emitido, String correo) {
        return Jwt.withTokenValue("t").header("alg", "HS256")
                .subject(String.valueOf(usuCodigo)).issuedAt(emitido)
                .claim("rol", "ALUMNO").claim("codigoUniversitario", "2021000002")
                .claim("nombres", "Ana").claim("apellidos", "Ríos").claim("correo", correo)
                .build();
    }

    private Lector guardado() {
        ArgumentCaptor<Lector> c = ArgumentCaptor.forClass(Lector.class);
        verify(repositorio).save(c.capture());
        return c.getValue();
    }

    // ---------- Consultas (reemplazan al cliente Feign de ms-usuarios) ----------

    @Test
    void obtenerPorCodigoDevuelveLaCopiaLocal() {
        when(repositorio.findByCodigoUniversitario("2021000002")).thenReturn(Optional.of(copia(true)));
        assertThat(service.obtenerPorCodigo("2021000002").nombres()).isEqualTo("Ana");
    }

    @Test
    void lectorQueNoEstaEnLaCopiaDa404() {
        when(repositorio.findById(99)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.obtenerPorId(99))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .hasMessageContaining("99");
    }

    // ---------- Eventos usuario.* ----------

    @Test
    void eventoDeUnUsuarioNuevoCreaLaCopia() {
        when(repositorio.findById(2)).thenReturn(Optional.empty());

        service.aplicar(evento("USUARIO_REGISTRADO", COPIA, "ana.rios@gmail.com", true));

        Lector l = guardado();
        assertThat(l.getUsuCodigo()).isEqualTo(2);
        assertThat(l.getDni()).isEqualTo("70000002");
        assertThat(l.getActivo()).isTrue();
        assertThat(l.getActualizadoEn()).isEqualTo(COPIA);
    }

    @Test
    void eventoDeDesactivacionDesactivaLaCopia() {
        when(repositorio.findById(2)).thenReturn(Optional.of(copia(true)));

        service.aplicar(evento("USUARIO_DESACTIVADO", COPIA.plusHours(1), "ana.rios@gmail.com", false));

        assertThat(guardado().getActivo()).isFalse();
    }

    @Test
    void eventoMasViejoQueLaCopiaSeIgnora() {   // llegó tarde (desorden en la cola)
        when(repositorio.findById(2)).thenReturn(Optional.of(copia(false)));

        service.aplicar(evento("USUARIO_ACTUALIZADO", COPIA.minusMinutes(5), "otro@gmail.com", true));

        verify(repositorio, never()).save(any());
    }

    // ---------- JWT del lector (autocorrección si se perdió un evento) ----------

    @Test
    void tokenDeUnLectorSinCopiaLaCrea() {
        when(repositorio.findById(2)).thenReturn(Optional.empty());

        service.sincronizarDesdeToken(token(2, DESPUES, "ana.rios@gmail.com"));

        Lector l = guardado();
        assertThat(l.getActivo()).isTrue();
        assertThat(l.getCorreo()).isEqualTo("ana.rios@gmail.com");
        assertThat(l.getActualizadoEn()).isEqualTo(LocalDateTime.of(2026, 12, 20, 11, 0, 0));
    }

    @Test
    void tokenMasNuevoActualizaElCorreoPeroNoReactiva() {
        when(repositorio.findById(2)).thenReturn(Optional.of(copia(false)));

        service.sincronizarDesdeToken(token(2, DESPUES, "ana.nuevo@gmail.com"));

        Lector l = guardado();
        assertThat(l.getCorreo()).isEqualTo("ana.nuevo@gmail.com");
        assertThat(l.getActivo()).isFalse();   // solo un evento de ms-usuarios cambia el estado
    }

    @Test
    void tokenEmitidoAntesDeLaCopiaNoLaModifica() {
        when(repositorio.findById(2)).thenReturn(Optional.of(copia(true)));

        service.sincronizarDesdeToken(token(2, ANTES, "viejo@gmail.com"));

        verify(repositorio, never()).save(any());
    }

    @Test
    void tokenSinCambiosNoEscribeEnLaBd() {
        when(repositorio.findById(2)).thenReturn(Optional.of(copia(true)));

        service.sincronizarDesdeToken(token(2, DESPUES, "ana.rios@gmail.com"));

        verify(repositorio, never()).save(any());
    }

    @Test
    void tokenAntiguoSinDatosDelLectorSeIgnora() {
        Jwt viejo = Jwt.withTokenValue("t").header("alg", "HS256").subject("2").issuedAt(DESPUES)
                .claim("rol", "ALUMNO").build();

        service.sincronizarDesdeToken(viejo);

        verifyNoInteractions(repositorio);
    }
}
