package pe.edu.unu.biblioteca.usuarios.kafka;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

// Copia los eventos de usuario en Kafka. Los datos entre servicios siguen viajando por RabbitMQ:
//   usuarios.eventos -> historial con retención de 1 minuto (actividad 5)
//   usuarios.estado  -> topic compactado: el último estado de cada cuenta (actividad 6)
// Si Kafka no está, se registra un aviso y nada falla.
@Slf4j
@Component
public class EspejoKafka {

    private final KafkaTemplate<String, String> kafka;
    private final String topic;
    private final String topicEstado;

    public EspejoKafka(KafkaTemplate<String, String> kafka,
                       @Value("${kafka.topic}") String topic,
                       @Value("${kafka.topic-estado}") String topicEstado) {
        this.kafka = kafka;
        this.topic = topic;
        this.topicEstado = topicEstado;
    }

    /** clave: misma clave -> misma partición -> orden garantizado para ese usuario */
    public void publicar(String clave, String json) {
        enviar(topic, clave, json);
    }

    /** Mismo evento en el topic compactado: Kafka terminará guardando solo el último de cada usuario-N */
    public void publicarEstado(String clave, String json) {
        enviar(topicEstado, clave, json);
    }

    private void enviar(String destino, String clave, String json) {
        try {
            kafka.send(destino, clave, json).whenComplete((r, error) -> {
                if (error != null) {
                    log.warn("Kafka no recibió el evento {}: {}", clave, error.getMessage());
                } else {
                    log.info("Kafka: {} -> {} partición {} offset {}", clave, destino,
                            r.getRecordMetadata().partition(), r.getRecordMetadata().offset());
                }
            });
        } catch (RuntimeException e) {   // p. ej. Kafka apagado (max.block.ms agotado)
            log.warn("Kafka no disponible, evento {} no copiado: {}", clave, e.getMessage());
        }
    }
}
