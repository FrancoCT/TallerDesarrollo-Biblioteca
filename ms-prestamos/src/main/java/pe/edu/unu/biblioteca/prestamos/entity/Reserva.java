package pe.edu.unu.biblioteca.prestamos.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

@Entity
@Table(name = "Reserva")
@Getter
@Setter
@NoArgsConstructor
public class Reserva {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ResCodigo")
    private Integer codigo;

    // Código visible para el lector, ej. R-000123
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "ResNumero", nullable = false, unique = true, length = 8)
    private String numero;

    // FK lógica -> ms-usuarios
    @Column(name = "UsuCodigo", nullable = false)
    private Integer usuCodigo;

    // FK lógica -> ms-libros
    @Column(name = "LibCodigo", nullable = false)
    private Integer libCodigo;

    @Column(name = "ResFechaReserva", nullable = false)
    private LocalDateTime fechaReserva;

    // RN09: fecha de reserva + 48 horas
    @Column(name = "ResFechaLimite", nullable = false)
    private LocalDateTime fechaLimite;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "ResEstado", nullable = false, length = 12)
    private EstadoReserva estado = EstadoReserva.PENDIENTE;

    // RN10: préstamo generado al entregar el libro
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "PreCodigo", unique = true)
    private Prestamo prestamo;

    // FK lógica -> bibliotecario que entregó
    @Column(name = "UsuCodigoBibliotecario")
    private Integer usuCodigoBibliotecario;

    @Column(name = "ResFechaEntrega")
    private LocalDateTime fechaEntrega;
}
