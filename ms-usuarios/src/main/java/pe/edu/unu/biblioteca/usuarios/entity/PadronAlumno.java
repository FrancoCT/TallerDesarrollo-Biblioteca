package pe.edu.unu.biblioteca.usuarios.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

// Copia del padrón de alumnos del sistema académico: solo un alumno matriculado puede crear su cuenta
@Entity
@Table(name = "PadronAlumno")
@Getter
@Setter
@NoArgsConstructor
public class PadronAlumno {

    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "PalCodigoUniversitario", length = 10)
    private String codigoUniversitario;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "PalDni", nullable = false, length = 8)
    private String dni;

    @Column(name = "PalNombres", nullable = false, length = 60)
    private String nombres;

    @Column(name = "PalApellidos", nullable = false, length = 80)
    private String apellidos;

    @Column(name = "PalCorreoInstitucional", nullable = false, length = 100)
    private String correoInstitucional;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "PalPeriodo", nullable = false, length = 7)
    private String periodo;

    @JdbcTypeCode(SqlTypes.TINYINT)
    @Column(name = "PalMatriculado", nullable = false)
    private Boolean matriculado;
}
