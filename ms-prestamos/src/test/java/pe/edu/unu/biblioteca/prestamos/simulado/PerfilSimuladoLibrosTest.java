package pe.edu.unu.biblioteca.prestamos.simulado;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import pe.edu.unu.biblioteca.prestamos.client.LibroClient;
import pe.edu.unu.biblioteca.prestamos.client.UsuarioClient;

import java.lang.reflect.Proxy;

import static org.assertj.core.api.Assertions.assertThat;

// Con "simulado-libros": ms-usuarios es el cliente Feign real y ms-libros el simulado
@SpringBootTest
@ActiveProfiles("simulado-libros")
class PerfilSimuladoLibrosTest {

    @Autowired UsuarioClient usuarioClient;
    @Autowired LibroClient libroClient;

    @Test
    void usuarioClientEsElFeignRealYLibroClientElSimulado() {
        assertThat(usuarioClient).isNotInstanceOf(UsuarioClientSimulado.class);
        assertThat(Proxy.isProxyClass(usuarioClient.getClass())).isTrue();   // proxy generado por Feign
        assertThat(libroClient).isInstanceOf(LibroClientSimulado.class);
    }
}
