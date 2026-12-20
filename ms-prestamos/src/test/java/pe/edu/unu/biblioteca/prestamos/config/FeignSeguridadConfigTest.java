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
import pe.edu.unu.biblioteca.prestamos.security.TokenServicio;
import pe.edu.unu.biblioteca.prestamos.support.ContextoSeguridad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

// El único cliente Feign que queda es el de ms-libros: siempre viaja con el token de servicio
@ExtendWith(MockitoExtension.class)
class FeignSeguridadConfigTest {

    @Mock TokenServicio tokenServicio;

    @AfterEach
    void limpiar() {
        ContextoSeguridad.limpiar();
    }

    private RequestTemplate aplicarALibros() {
        RequestInterceptor interceptor = new FeignSeguridadConfig().propagarToken(tokenServicio);
        RequestTemplate template = new RequestTemplate();
        template.feignTarget(new Target.HardCodedTarget<>(LibroClient.class, "ms-libros", "http://localhost:8082"));
        interceptor.apply(template);
        return template;
    }

    @Test
    void sinUsuarioUsaElTokenDeServicio() {
        when(tokenServicio.obtener()).thenReturn("token-servicio");

        assertThat(aplicarALibros().headers().get("Authorization")).containsExactly("Bearer token-servicio");
    }

    @Test
    void conUsuarioEnSesionTambienUsaElTokenDeServicio() {
        ContextoSeguridad.autenticar(2, "ALUMNO");   // el token del lector NO se reenvía a ms-libros
        when(tokenServicio.obtener()).thenReturn("token-servicio");

        assertThat(aplicarALibros().headers().get("Authorization")).containsExactly("Bearer token-servicio");
    }
}
