package pe.edu.unu.biblioteca.usuarios.config;

import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

// ms-usuarios solo PUBLICA: declara el exchange y nada más. Cada servicio interesado declara su propia
// cola y su binding (ms-usuarios no sabe quién escucha, y así no depende de nadie).
@Configuration
@EnableAsync
public class EventosConfig {

    @Bean
    public TopicExchange eventosExchange(@Value("${eventos.exchange}") String exchange) {
        return ExchangeBuilder.topicExchange(exchange).durable(true).build();
    }
}
