package pe.edu.unu.biblioteca.notificaciones.config;

import org.springframework.amqp.core.*;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

// Topología de eventos (RF11, RNF09). ms-notificaciones es el DUEÑO de su cola: ningún otro servicio la declara.
// Solo se enlaza a los eventos que convierte en correo (no recibe, por ejemplo, los usuario.* de ms-usuarios).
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

    // Los 6 tipos de evento de ms-prestamos (prestamo.registrado, prestamo.por-vencer, devolucion.registrada,
    // sancion.generada, reserva.registrada, reserva.vencida) y los 3 de ms-usuarios (cuenta.codigo-verificacion,
    // cuenta.codigo-recuperacion, cuenta.codigo-activacion)
    public static final List<String> CLAVES = List.of("prestamo.*", "devolucion.*", "sancion.*", "reserva.*", "cuenta.*");

    @Bean
    public Declarables notificacionesBindings(Queue notificacionesQueue, TopicExchange eventosExchange) {
        return new Declarables(CLAVES.stream()
                .map(clave -> BindingBuilder.bind(notificacionesQueue).to(eventosExchange).with(clave))
                .toList());
    }

    @Bean
    public Binding notificacionesDlqBinding(Queue notificacionesDlq, DirectExchange eventosDlx) {
        return BindingBuilder.bind(notificacionesDlq).to(eventosDlx).with(COLA_MUERTOS);
    }
}
