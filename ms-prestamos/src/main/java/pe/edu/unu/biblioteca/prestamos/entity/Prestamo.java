package pe.edu.unu.biblioteca.prestamos.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDate;
import java.time.LocalDateTime;

// Una solicitud del lector que, al recogerse, se convierte en préstamo (rediseño, fase 4)
@Entity
@Table(name = "Prestamo")
@Getter
@Setter
@NoArgsConstructor
public class Prestamo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "PreCodigo")
    private Integer codigo;

    // Lo presenta el lector al recoger, ej. R-000123 (null en préstamos antiguos hechos en el mostrador)
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "PreCodigoRecojo", unique = true, length = 8)
    private String codigoRecojo;

    // FK lógica -> ms-usuarios (lector)
    @Column(name = "UsuCodigo", nullable = false)
    private Integer usuCodigo;

    // FK lógica -> ms-libros
    @Column(name = "LibCodigo", nullable = false)
    private Integer libCodigo;

    // FK lógica -> bibliotecario que entregó el libro (null mientras no se recoge)
    @Column(name = "UsuCodigoBibliotecario")
    private Integer usuCodigoBibliotecario;

    @Column(name = "PreFechaSolicitud", nullable = false)
    private LocalDateTime fechaSolicitud;

    // RN09: solicitud + 48 horas
    @Column(name = "PreFechaLimiteRecojo")
    private LocalDateTime fechaLimiteRecojo;

    // Entrega en el mostrador
    @Column(name = "PreFechaPrestamo")
    private LocalDateTime fechaPrestamo;

    // RN02: entrega + 7 días ALUMNO, + 14 días DOCENTE
    @Column(name = "PreFechaVencimiento")
    private LocalDate fechaVencimiento;

    @Column(name = "PreFechaDevolucion")
    private LocalDateTime fechaDevolucion;

    @Column(name = "PreDiasRetraso", nullable = false)
    private Short diasRetraso = 0;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "PreEstado", nullable = false, length = 25)
    private EstadoPrestamo estado = EstadoPrestamo.SOLICITADO;
}
