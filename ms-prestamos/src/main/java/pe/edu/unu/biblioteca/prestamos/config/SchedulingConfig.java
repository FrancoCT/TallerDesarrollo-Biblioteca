package pe.edu.unu.biblioteca.prestamos.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

// Tareas programadas (RN09, RF11, RNF09) y envío asíncrono de eventos después del commit (RNF02)
@Configuration
@EnableScheduling
@EnableAsync
public class SchedulingConfig {

    public static final String EJECUTOR_EVENTOS = "ejecutorEventos";

    // Hilos "eventos-1/2": el envío a RabbitMQ no retrasa la respuesta HTTP; si falla, el outbox reintenta
    @Bean(name = EJECUTOR_EVENTOS)
    public ThreadPoolTaskExecutor ejecutorEventos() {
        ThreadPoolTaskExecutor ejecutor = new ThreadPoolTaskExecutor();
        ejecutor.setCorePoolSize(2);
        ejecutor.setMaxPoolSize(2);
        ejecutor.setQueueCapacity(500);
        ejecutor.setThreadNamePrefix("eventos-");
        ejecutor.initialize();
        return ejecutor;
    }
}
