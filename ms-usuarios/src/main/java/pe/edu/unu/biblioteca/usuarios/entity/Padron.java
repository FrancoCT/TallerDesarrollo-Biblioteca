package pe.edu.unu.biblioteca.usuarios.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

// Copia del padrón del sistema académico: solo quien figura aquí (y está vigente) puede crear su cuenta
@Entity
@Table(name = "PadronUniversitario")
@Getter
@Setter
@NoArgsConstructor
public class Padron {

    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "PadCodigoUniversitario", length = 10)
    private String codigoUniversitario;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "PadDni", nullable = false, length = 8)
    private String dni;

    @Column(name = "PadNombres", nullable = false, length = 60)
    private String nombres;

    @Column(name = "PadApellidos", nullable = false, length = 80)
    private String apellidos;

    @Column(name = "PadCorreoInstitucional", nullable = false, length = 100)
    private String correoInstitucional;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "PadTipo", nullable = false, length = 15)
    private TipoUsuario tipo;

    // 1 = matriculado (alumno) o en actividad (docente) en el periodo
    @JdbcTypeCode(SqlTypes.TINYINT)
    @Column(name = "PadVigente", nullable = false)
    private Boolean vigente;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "PadPeriodo", nullable = false, length = 7)
    private String periodo;
}
