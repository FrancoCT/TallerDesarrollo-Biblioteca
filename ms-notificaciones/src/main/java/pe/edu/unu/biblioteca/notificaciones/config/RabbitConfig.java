package pe.edu.unu.biblioteca.notificaciones.config;

import org.springframework.amqp.core.*;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// Topología de eventos (RF11, RNF09): COPIA EXACTA de ms-prestamos, que es quien la define.
// Si un argumento difiere, RabbitMQ rechaza la declaración con PRECONDITION_FAILED.
@Configuration
public class RabbitConfig {

    public static final String EXCHANGE = "biblioteca.eventos";
    public static final String DLX = "biblioteca.eventos.dlx";
    public static final String COLA = "notificaciones.q";
    public static final String COLA_MUERTOS = "notificaciones.dlq";

    @Bean
    public TopicExchange eventosExchange() {
        return ExchangeBuilder.topicExchange(EXCHANGE).durable(true).build();
    }

    @Bean
    public DirectExchange eventosDlx() {
        return ExchangeBuilder.directExchange(DLX).durable(true).build();
    }

    @Bean
    public Queue notificacionesQueue() {
        return QueueBuilder.durable(COLA)
                .withArgument("x-dead-letter-exchange", DLX)
                .withArgument("x-dead-letter-routing-key", COLA_MUERTOS)
                .build();
    }

    @Bean
    public Queue notificacionesDlq() {
        return QueueBuilder.durable(COLA_MUERTOS).build();
    }

    // "#": la cola recibe los 6 tipos de evento
    @Bean
    public Binding notificacionesBinding(Queue notificacionesQueue, TopicExchange eventosExchange) {
        return BindingBuilder.bind(notificacionesQueue).to(eventosExchange).with("#");
    }

    @Bean
    public Binding notificacionesDlqBinding(Queue notificacionesDlq, DirectExchange eventosDlx) {
        return BindingBuilder.bind(notificacionesDlq).to(eventosDlx).with(COLA_MUERTOS);
    }
}
