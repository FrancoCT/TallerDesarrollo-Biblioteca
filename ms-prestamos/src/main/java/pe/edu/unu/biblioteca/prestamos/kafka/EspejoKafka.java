package pe.edu.unu.biblioteca.prestamos.kafka;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import pe.edu.unu.biblioteca.prestamos.event.TipoEvento;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

// Copia en Kafka cada evento ya confirmado por RabbitMQ. Los datos entre servicios siguen viajando por RabbitMQ:
//   prestamos.eventos    -> historial con retención de 1 minuto (actividad 5)
//   prestamos.ejemplares -> topic compactado: los ejemplares en uso de cada libro, solo el último valor (actividad 6)
// Si Kafka no está, nada falla.
@Slf4j
@Component
public class EspejoKafka {

    private final KafkaTemplate<String, String> kafka;
    private final JsonMapper json;
    private final String topic;
    private final String topicEstado;

    public EspejoKafka(KafkaTemplate<String, String> kafka, JsonMapper json,
                       @Value("${kafka.topic}") String topic,
                       @Value("${kafka.topic-estado}") String topicEstado) {
        this.kafka = kafka;
        this.json = json;
        this.topic = topic;
        this.topicEstado = topicEstado;
    }

    public void publicar(String payload) {
        String clave = clave(payload);
        enviar(topic, clave, payload);
        // ejemplares.actualizados lleva el número ABSOLUTO en uso: el último valor de libro-N es el stock vigente
        if (esEjemplares(payload)) {
            enviar(topicEstado, clave, payload);
        }
    }

    private void enviar(String destino, String clave, String payload) {
        try {
            kafka.send(destino, clave, payload).whenComplete((r, error) -> {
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

    boolean esEjemplares(String payload) {
        try {
            JsonNode n = json.readTree(payload);
            return TipoEvento.EJEMPLARES_ACTUALIZADOS.name().equals(n.path("tipo").asString(""))
                    && n.hasNonNull("libCodigo");
        } catch (RuntimeException e) {
            return false;
        }
    }
}
