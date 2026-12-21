package pe.edu.unu.biblioteca.prestamos.config;

import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.amqp.autoconfigure.RabbitListenerRetrySettingsCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// Topología de eventos. Cada servicio declara SOLO lo suyo:
//  - el exchange biblioteca.eventos (donde ms-prestamos publica prestamo.*, reserva.*, ...)
//  - su propia cola prestamos.usuarios.q para recibir los eventos usuario.* de ms-usuarios
//  - su propia cola prestamos.libros.q para recibir los eventos libro.* de ms-libros
// La cola notificaciones.q la declara ms-notificaciones, que es su dueño.
@Configuration
public class RabbitConfig {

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
    public Queue usuariosQueue(@Value("${eventos.cola-usuarios}") String cola) {
        return QueueBuilder.durable(cola)
                .withArgument("x-dead-letter-exchange", DLX)
                .withArgument("x-dead-letter-routing-key", cola + ".dlq")
                .build();
    }

    @Bean
    public Queue usuariosDlq(@Value("${eventos.cola-usuarios}") String cola) {
        return QueueBuilder.durable(cola + ".dlq").build();
    }

    // usuario.registrado, usuario.actualizado, usuario.desactivado
    @Bean
    public Binding usuariosBinding(Queue usuariosQueue, TopicExchange eventosExchange) {
        return BindingBuilder.bind(usuariosQueue).to(eventosExchange).with("usuario.*");
    }

    @Bean
    public Binding usuariosDlqBinding(Queue usuariosDlq, DirectExchange eventosDlx) {
        return BindingBuilder.bind(usuariosDlq).to(eventosDlx).with(usuariosDlq.getName());
    }

    @Bean
    public Queue librosQueue(@Value("${eventos.cola-libros}") String cola) {
        return QueueBuilder.durable(cola)
                .withArgument("x-dead-letter-exchange", DLX)
                .withArgument("x-dead-letter-routing-key", cola + ".dlq")
                .build();
    }

    @Bean
    public Queue librosDlq(@Value("${eventos.cola-libros}") String cola) {
        return QueueBuilder.durable(cola + ".dlq").build();
    }

    // libro.registrado, libro.actualizado, libro.sincronizado
    @Bean
    public Binding librosBinding(Queue librosQueue, TopicExchange eventosExchange) {
        return BindingBuilder.bind(librosQueue).to(eventosExchange).with("libro.*");
    }

    @Bean
    public Binding librosDlqBinding(Queue librosDlq, DirectExchange eventosDlx) {
        return BindingBuilder.bind(librosDlq).to(eventosDlx).with(librosDlq.getName());
    }

    // Igual que en ms-notificaciones (comprobado en vivo allí): en Spring Boot 4 los reintentos también
    // repiten AmqpRejectAndDontRequeueException; con esta exclusión un mensaje inválido va directo a la DLQ.
    @Bean
    public RabbitListenerRetrySettingsCustomizer noReintentarRechazos() {
        return ajustes -> ajustes.getExceptionExcludes().add(AmqpRejectAndDontRequeueException.class);
    }
}
