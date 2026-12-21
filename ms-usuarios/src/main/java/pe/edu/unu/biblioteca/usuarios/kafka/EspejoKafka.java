package pe.edu.unu.biblioteca.usuarios.kafka;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

// Copia cada evento de usuario en el topic de Kafka (actividad 5). Es solo un registro con retención de 1 minuto:
// los datos entre servicios siguen viajando por RabbitMQ. Si Kafka no está, se registra un aviso y nada falla.
@Slf4j
@Component
public class EspejoKafka {

    private final KafkaTemplate<String, String> kafka;
    private final String topic;

    public EspejoKafka(KafkaTemplate<String, String> kafka, @Value("${kafka.topic}") String topic) {
        this.kafka = kafka;
        this.topic = topic;
    }

    /** clave: misma clave -> misma partición -> orden garantizado para ese usuario */
    public void publicar(String clave, String json) {
        try {
            kafka.send(topic, clave, json).whenComplete((r, error) -> {
                if (error != null) {
                    log.warn("Kafka no recibió el evento {}: {}", clave, error.getMessage());
                } else {
                    log.info("Kafka: {} -> {} partición {} offset {}", clave, topic,
                            r.getRecordMetadata().partition(), r.getRecordMetadata().offset());
                }
            });
        } catch (RuntimeException e) {   // p. ej. Kafka apagado (max.block.ms agotado)
            log.warn("Kafka no disponible, evento {} no copiado: {}", clave, e.getMessage());
        }
    }
}
