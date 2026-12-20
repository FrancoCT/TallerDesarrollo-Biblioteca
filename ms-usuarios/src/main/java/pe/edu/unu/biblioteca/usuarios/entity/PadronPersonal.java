package pe.edu.unu.biblioteca.usuarios.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

// Copia del padrón de personal de RR.HH.: docentes (se registran solos) y bibliotecarios (los da de alta
// otro bibliotecario). El personal administrativo no tiene cuenta en la biblioteca.
@Entity
@Table(name = "PadronPersonal")
@Getter
@Setter
@NoArgsConstructor
public class PadronPersonal {

    public enum Cargo { DOCENTE, BIBLIOTECARIO, ADMINISTRATIVO }

    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "PpeCodigo", length = 10)
    private String codigo;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "PpeDni", nullable = false, length = 8)
    private String dni;

    @Column(name = "PpeNombres", nullable = false, length = 60)
    private String nombres;

    @Column(name = "PpeApellidos", nullable = false, length = 80)
    private String apellidos;

    @Column(name = "PpeCorreoInstitucional", nullable = false, length = 100)
    private String correoInstitucional;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "PpeCargo", nullable = false, length = 15)
    private Cargo cargo;

    @JdbcTypeCode(SqlTypes.TINYINT)
    @Column(name = "PpeEnActividad", nullable = false)
    private Boolean enActividad;
}
