package pe.edu.unu.biblioteca.prestamos.simulado;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import pe.edu.unu.biblioteca.prestamos.client.LibroClient;

import static org.assertj.core.api.Assertions.assertThat;

// Con "simulado-libros" ms-libros es el simulado. ms-usuarios ya no tiene cliente: los lectores son copia local.
@SpringBootTest
@ActiveProfiles("simulado-libros")
class PerfilSimuladoLibrosTest {

    @Autowired LibroClient libroClient;

    @Test
    void libroClientEsElSimulado() {
        assertThat(libroClient).isInstanceOf(LibroClientSimulado.class);
    }
}
