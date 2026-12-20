package pe.edu.unu.biblioteca.prestamos.config;

import feign.RequestInterceptor;
import feign.RequestTemplate;
import feign.Target;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pe.edu.unu.biblioteca.prestamos.client.LibroClient;
import pe.edu.unu.biblioteca.prestamos.client.UsuarioClient;
import pe.edu.unu.biblioteca.prestamos.security.TokenServicio;
import pe.edu.unu.biblioteca.prestamos.support.ContextoSeguridad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FeignSeguridadConfigTest {

    @Mock TokenServicio tokenServicio;

    @AfterEach
    void limpiar() {
        ContextoSeguridad.limpiar();
    }

    // Simula una petición dirigida al @FeignClient con el nombre indicado.
    private RequestTemplate aplicar(Target<?> destino) {
        RequestInterceptor interceptor = new FeignSeguridadConfig().propagarToken(tokenServicio);
        RequestTemplate template = new RequestTemplate();
        template.feignTarget(destino);
        interceptor.apply(template);
        return template;
    }

    private static Target<?> usuarios() {
        return new Target.HardCodedTarget<>(UsuarioClient.class, "ms-usuarios", "http://localhost:8081");
    }

    private static Target<?> libros() {
        return new Target.HardCodedTarget<>(LibroClient.class, "ms-libros", "http://localhost:8082");
    }

    @Test
    void conUsuarioEnSesionReenviaSuToken() {
        ContextoSeguridad.autenticar(1, "BIBLIOTECARIO");   // el helper usa el valor de token "t"

        assertThat(aplicar(usuarios()).headers().get("Authorization")).containsExactly("Bearer t");
        verifyNoInteractions(tokenServicio);
    }

    @Test
    void sinUsuarioUsaElTokenDeServicio() {
        when(tokenServicio.obtener()).thenReturn("token-servicio");

        assertThat(aplicar(usuarios()).headers().get("Authorization")).containsExactly("Bearer token-servicio");
    }

    @Test
    void conUsuarioEnSesionMsLibrosUsaTokenDeServicioYMsUsuariosElDelUsuario() {
        ContextoSeguridad.autenticar(1, "LECTOR");
        when(tokenServicio.obtener()).thenReturn("token-servicio");

        assertThat(aplicar(libros()).headers().get("Authorization")).containsExactly("Bearer token-servicio");
        assertThat(aplicar(usuarios()).headers().get("Authorization")).containsExactly("Bearer t");
    }
}
