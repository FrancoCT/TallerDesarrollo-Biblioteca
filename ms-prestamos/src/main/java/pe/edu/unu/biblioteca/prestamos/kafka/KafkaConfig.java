package pe.edu.unu.biblioteca.prestamos.kafka;

import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.config.TopicConfig;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

// Actividad 5 (Kafka): topic con retención de 1 minuto. Lo crea ms-prestamos al arrancar (KafkaAdmin).
//   retention.ms=60000 -> un registro se borra cuando tiene más de 1 minuto, lo haya leído alguien o no
//   segment.ms=10000   -> Kafka borra por segmentos; con segmentos de 10 s el borrado se nota al minuto
// El broker revisa la retención cada 10 s (KAFKA_LOG_RETENTION_CHECK_INTERVAL_MS en docker-compose.yml).
@Configuration
public class KafkaConfig {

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
}
