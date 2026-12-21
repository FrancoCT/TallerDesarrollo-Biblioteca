package pe.edu.unu.biblioteca.prestamos.kafka;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

// Copia cada evento ya confirmado por RabbitMQ en el topic de Kafka (actividad 5). Es solo un registro con
// retención de 1 minuto: los datos entre servicios siguen viajando por RabbitMQ. Si Kafka no está, nada falla.
@Slf4j
@Component
public class EspejoKafka {

    private final KafkaTemplate<String, String> kafka;
    private final JsonMapper json;
    private final String topic;

    public EspejoKafka(KafkaTemplate<String, String> kafka, JsonMapper json, @Value("${kafka.topic}") String topic) {
        this.kafka = kafka;
        this.json = json;
        this.topic = topic;
    }

    public void publicar(String payload) {
        String clave = clave(payload);
        try {
            kafka.send(topic, clave, payload).whenComplete((r, error) -> {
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

    // Misma clave -> misma partición -> orden garantizado: los eventos de un lector (usuario-N) o de los
    // ejemplares de un libro (libro-N) se leen en el orden en que ocurrieron
    String clave(String payload) {
        try {
            JsonNode n = json.readTree(payload);
            if (n.hasNonNull("usuCodigo")) return "usuario-" + n.get("usuCodigo").asInt();
            if (n.hasNonNull("libCodigo")) return "libro-" + n.get("libCodigo").asInt();
            return n.path("eventoId").asString(null);
        } catch (RuntimeException e) {
            return null;   // sin clave: Kafka reparte el registro entre las particiones
        }
    }
}
