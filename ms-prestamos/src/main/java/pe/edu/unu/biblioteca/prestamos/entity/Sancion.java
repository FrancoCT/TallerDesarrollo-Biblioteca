package pe.edu.unu.biblioteca.prestamos.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDate;

@Entity
@Table(name = "Sancion")
@Getter
@Setter
@NoArgsConstructor
public class Sancion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "SanCodigo")
    private Integer codigo;

    // FK física: préstamo que originó la sanción (máx. 1 sanción por préstamo)
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "PreCodigo", nullable = false, unique = true)
    private Prestamo prestamo;

    // FK lógica -> ms-usuarios
    @Column(name = "UsuCodigo", nullable = false)
    private Integer usuCodigo;

    @Column(name = "SanFechaInicio", nullable = false)
    private LocalDate fechaInicio;

    // RN07: día en que el lector vuelve a estar habilitado
    @Column(name = "SanFechaFin", nullable = false)
    private LocalDate fechaFin;

    @Column(name = "SanMotivo", nullable = false, length = 200)
    private String motivo;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "SanEstado", nullable = false, length = 10)
    private EstadoSancion estado = EstadoSancion.VIGENTE;
}
