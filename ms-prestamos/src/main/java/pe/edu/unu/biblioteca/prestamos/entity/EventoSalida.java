package pe.edu.unu.biblioteca.prestamos.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

// Outbox (RNF09, CP-15): evento guardado junto con la operación de negocio, pendiente o enviado a RabbitMQ
@Entity
@Table(name = "EventoSalida")
@Getter
@Setter
@NoArgsConstructor
public class EventoSalida {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "EvsCodigo")
    private Integer codigo;

    // UUID del evento: ms-notificaciones lo usa para descartar duplicados
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "EvsEventoId", nullable = false, unique = true, length = 36)
    private String eventoId;

    @Column(name = "EvsTipo", nullable = false, length = 30)
    private String tipo;

    @Column(name = "EvsRoutingKey", nullable = false, length = 40)
    private String routingKey;

    // JSON del evento (EventoNotificacion o EventoEjemplares)
    @Column(name = "EvsPayload", nullable = false, length = 2000)
    private String payload;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "EvsEstado", nullable = false, length = 10)
    private EstadoEvento estado = EstadoEvento.PENDIENTE;

    @Column(name = "EvsIntentos", nullable = false)
    private Integer intentos = 0;

    @Column(name = "EvsFechaCreacion", nullable = false)
    private LocalDateTime fechaCreacion;

    @Column(name = "EvsFechaEnvio")
    private LocalDateTime fechaEnvio;

    @Column(name = "EvsUltimoError", length = 300)
    private String ultimoError;
}
