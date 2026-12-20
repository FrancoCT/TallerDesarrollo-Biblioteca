package pe.edu.unu.biblioteca.notificaciones.config;

import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.boot.amqp.autoconfigure.RabbitListenerRetrySettingsCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// Reintentos del listener (CP-17). En Spring Boot 4 la política reintenta CUALQUIER excepción
// (exceptionExcludes vacío), incluida AmqpRejectAndDontRequeueException: un evento inválido
// daba todas las vueltas y un FALLIDO se perdía en el último intento. Comprobado en vivo.
// Con esta exclusión esa excepción va directo a notificaciones.dlq (el filtro revisa las causas).
@Configuration
public class ReintentosConfig {

    @Bean
    public RabbitListenerRetrySettingsCustomizer noReintentarRechazos() {
        return ajustes -> ajustes.getExceptionExcludes().add(AmqpRejectAndDontRequeueException.class);
    }
}
