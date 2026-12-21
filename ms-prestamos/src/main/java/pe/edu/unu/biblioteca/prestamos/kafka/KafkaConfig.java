package pe.edu.unu.biblioteca.prestamos.kafka;

import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.config.TopicConfig;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

// Los dos topics de ms-prestamos. Los crea el servicio al arrancar (KafkaAdmin).
@Configuration
public class KafkaConfig {

    // Actividad 5: RETENCIÓN. Historial de eventos que se borra solo al minuto.
    //   retention.ms=60000 -> un registro se borra cuando tiene más de 1 minuto, lo haya leído alguien o no
    //   segment.ms=10000   -> Kafka borra por segmentos; con segmentos de 10 s el borrado se nota al minuto
    // El broker revisa la retención cada 10 s (KAFKA_LOG_RETENTION_CHECK_INTERVAL_MS en docker-compose.yml).
    @Bean
    NewTopic topicEventos(@Value("${kafka.topic}") String topic,
                          @Value("${kafka.retencion-ms}") String retencion,
                          @Value("${kafka.segmento-ms}") String segmento) {
        return TopicBuilder.name(topic)
                .partitions(3)          // 3 particiones: la clave (usuario-N o libro-N) decide en cuál cae
                .replicas(1)            // un solo broker en Docker
                .config(TopicConfig.RETENTION_MS_CONFIG, retencion)
                .config(TopicConfig.SEGMENT_MS_CONFIG, segmento)
                .build();
    }

    // Actividad 6: LOG COMPACTION. Ejemplares en uso de cada libro: Kafka conserva solo el ÚLTIMO valor de cada
    // clave libro-N, como una tabla de stock. Nunca se borra por tiempo.
    //   cleanup.policy=compact         -> compactar en vez de borrar por tiempo
    //   segment.ms=10000               -> el segmento activo NO se compacta; se cierra a los 10 s (con el siguiente mensaje)
    //   min.cleanable.dirty.ratio=0.01 -> compacta apenas haya algo repetido (por defecto espera al 50 %)
    //   min.compaction.lag.ms=0        -> un valor viejo puede eliminarse enseguida
    @Bean
    NewTopic topicEjemplares(@Value("${kafka.topic-estado}") String topic,
                             @Value("${kafka.segmento-ms}") String segmento) {
        return TopicBuilder.name(topic)
                .partitions(1)          // una partición: todo el estado en un solo log, fácil de revisar
                .replicas(1)
                .compact()
                .config(TopicConfig.SEGMENT_MS_CONFIG, segmento)
                .config(TopicConfig.MIN_CLEANABLE_DIRTY_RATIO_CONFIG, "0.01")
                .config(TopicConfig.MIN_COMPACTION_LAG_MS_CONFIG, "0")
                .config(TopicConfig.DELETE_RETENTION_MS_CONFIG, "1000")
                .build();
    }
}
