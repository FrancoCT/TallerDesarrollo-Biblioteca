package pe.edu.unu.biblioteca.libros.config;

import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.amqp.autoconfigure.RabbitListenerRetrySettingsCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

// Topología de eventos de ms-libros (rediseño, fase 5). Cada servicio declara SOLO lo suyo:
//  - el exchange biblioteca.eventos, donde publica libro.* (no sabe quién escucha)
//  - su propia cola libros.ejemplares.q para recibir ejemplares.* de ms-prestamos
@Configuration
@EnableAsync
public class EventosConfig {

    public static final String DLX = "biblioteca.eventos.dlx";

    @Bean
    public TopicExchange eventosExchange(@Value("${eventos.exchange}") String exchange) {
        return ExchangeBuilder.topicExchange(exchange).durable(true).build();
    }

    @Bean
    public DirectExchange eventosDlx() {
        return ExchangeBuilder.directExchange(DLX).durable(true).build();
    }

    @Bean
    public Queue ejemplaresQueue(@Value("${eventos.cola-ejemplares}") String cola) {
        return QueueBuilder.durable(cola)
                .withArgument("x-dead-letter-exchange", DLX)
                .withArgument("x-dead-letter-routing-key", cola + ".dlq")
                .build();
    }

    @Bean
    public Queue ejemplaresDlq(@Value("${eventos.cola-ejemplares}") String cola) {
        return QueueBuilder.durable(cola + ".dlq").build();
    }

    @Bean
    public Binding ejemplaresBinding(Queue ejemplaresQueue, TopicExchange eventosExchange) {
        return BindingBuilder.bind(ejemplaresQueue).to(eventosExchange).with("ejemplares.*");
    }

    @Bean
    public Binding ejemplaresDlqBinding(Queue ejemplaresDlq, DirectExchange eventosDlx) {
        return BindingBuilder.bind(ejemplaresDlq).to(eventosDlx).with(ejemplaresDlq.getName());
    }

    // Igual que en ms-prestamos y ms-notificaciones: un mensaje inválido va directo a la DLQ, sin reintentos
    @Bean
    public RabbitListenerRetrySettingsCustomizer noReintentarRechazos() {
        return ajustes -> ajustes.getExceptionExcludes().add(AmqpRejectAndDontRequeueException.class);
    }
}
