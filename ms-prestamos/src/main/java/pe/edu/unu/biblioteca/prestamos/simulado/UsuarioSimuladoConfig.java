package pe.edu.unu.biblioteca.prestamos.simulado;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import pe.edu.unu.biblioteca.prestamos.client.UsuarioClient;

// Solo con el perfil "simulado": reemplaza al cliente Feign real de ms-usuarios
@Configuration
@Profile("simulado")
public class UsuarioSimuladoConfig {

    @Bean
    @Primary
    public UsuarioClient usuarioClientSimulado() {
        return new UsuarioClientSimulado();
    }
}
