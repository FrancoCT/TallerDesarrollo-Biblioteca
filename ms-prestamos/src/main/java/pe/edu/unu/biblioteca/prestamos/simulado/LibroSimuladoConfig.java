package pe.edu.unu.biblioteca.prestamos.simulado;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import pe.edu.unu.biblioteca.prestamos.client.LibroClient;

// Con "simulado" o "simulado-libros": reemplaza al cliente Feign real de ms-libros.
// "simulado-libros" deja el cliente real de ms-usuarios (pruebas con login real).
@Configuration
@Profile({"simulado", "simulado-libros"})
public class LibroSimuladoConfig {

    @Bean
    @Primary
    public LibroClient libroClientSimulado() {
        return new LibroClientSimulado();
    }
}
