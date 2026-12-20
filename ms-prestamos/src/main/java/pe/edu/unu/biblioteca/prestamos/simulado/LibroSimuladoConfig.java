package pe.edu.unu.biblioteca.prestamos.simulado;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import pe.edu.unu.biblioteca.prestamos.client.LibroClient;

// Con "simulado" o "simulado-libros": reemplaza al cliente Feign real de ms-libros.
// "simulado-libros" se mantiene por compatibilidad (los lectores ya salen de la copia local).
@Configuration
@Profile({"simulado", "simulado-libros"})
public class LibroSimuladoConfig {

    @Bean
    @Primary
    public LibroClient libroClientSimulado() {
        return new LibroClientSimulado();
    }
}
