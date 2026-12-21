package pe.edu.unu.biblioteca.notificaciones.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

@Entity
@Table(name = "Notificacion")
@Getter
@Setter
@NoArgsConstructor
public class Notificacion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "NotCodigo")
    private Integer codigo;

    // UUID del evento recibido: UNIQUE = idempotencia (RNF09, CP-16)
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "NotEventoId", nullable = false, unique = true, length = 36)
    private String eventoId;

    // FK lógica -> ms-usuarios
    @Column(name = "UsuCodigo", nullable = false)
    private Integer usuCodigo;

    // FK lógica -> ms-prestamos (solo eventos de préstamo)
    @Column(name = "PreCodigo")
    private Integer preCodigo;

    // Código de recojo R-000123 (solo eventos reserva.*: solicitud registrada o vencida)
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "ResNumero", length = 8)
    private String resNumero;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "NotTipo", nullable = false, length = 30)
    private TipoEvento tipo;

    @Column(name = "NotCorreo", nullable = false, length = 100)
    private String correo;

    @Column(name = "NotAsunto", nullable = false, length = 150)
    private String asunto;

    @Column(name = "NotMensaje", nullable = false, length = 500)
    private String mensaje;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "NotEstado", nullable = false, length = 10)
    private EstadoNotificacion estado = EstadoNotificacion.PENDIENTE;

    // Intentos de envío realizados (0 a 3)
    @JdbcTypeCode(SqlTypes.TINYINT)
    @Column(name = "NotIntentos", nullable = false)
    private Integer intentos = 0;

    @Column(name = "NotFechaCreacion", nullable = false)
    private LocalDateTime fechaCreacion;

    @Column(name = "NotFechaEnvio")
    private LocalDateTime fechaEnvio;
}
