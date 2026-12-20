package pe.edu.unu.biblioteca.prestamos.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDate;
import java.time.LocalDateTime;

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

    // FK lógica -> ms-usuarios (lector)
    @Column(name = "UsuCodigo", nullable = false)
    private Integer usuCodigo;

    // FK lógica -> ms-libros
    @Column(name = "LibCodigo", nullable = false)
    private Integer libCodigo;

    // FK lógica -> ms-usuarios (bibliotecario)
    @Column(name = "UsuCodigoBibliotecario", nullable = false)
    private Integer usuCodigoBibliotecario;

    @Column(name = "PreFechaPrestamo", nullable = false)
    private LocalDateTime fechaPrestamo;

    // RN02: +7 días ALUMNO, +14 días DOCENTE
    @Column(name = "PreFechaVencimiento", nullable = false)
    private LocalDate fechaVencimiento;

    @Column(name = "PreFechaDevolucion")
    private LocalDateTime fechaDevolucion;

    @Column(name = "PreDiasRetraso", nullable = false)
    private Short diasRetraso = 0;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "PreEstado", nullable = false, length = 25)
    private EstadoPrestamo estado = EstadoPrestamo.ACTIVO;

    @PrePersist
    void alCrear() {
        if (fechaPrestamo == null) {
            fechaPrestamo = LocalDateTime.now();
        }
    }
}
