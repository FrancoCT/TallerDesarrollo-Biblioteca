package pe.edu.unu.biblioteca.gateway;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

// Reloj inyectable: las pruebas pueden fijar la hora para comprobar el vencimiento del token
@Configuration
public class RelojConfig {

    @Bean
    Clock reloj() {
        return Clock.systemUTC();
    }
}
