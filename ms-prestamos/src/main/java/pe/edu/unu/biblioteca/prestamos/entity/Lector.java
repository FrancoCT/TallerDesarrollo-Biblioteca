package pe.edu.unu.biblioteca.prestamos.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import pe.edu.unu.biblioteca.prestamos.dto.LectorDto;

import java.time.LocalDateTime;

// Copia LOCAL de los datos del usuario que necesita ms-prestamos. La llenan los eventos usuario.* de
// ms-usuarios y el JWT de cada petición. Así ms-prestamos sigue atendiendo aunque ms-usuarios esté caído.
@Entity
@Table(name = "Lector")
@Getter
@Setter
@NoArgsConstructor
public class Lector {

    // Mismo id que en ms-usuarios (no es autoincremental)
    @Id
    @Column(name = "UsuCodigo")
    private Integer usuCodigo;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "LecCodigoUniversitario", nullable = false, length = 10)
    private String codigoUniversitario;

    // Solo llega por evento (el JWT no lo trae); puede ser null hasta entonces
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "LecDni", length = 8)
    private String dni;

    @Column(name = "LecNombres", nullable = false, length = 60)
    private String nombres;

    @Column(name = "LecApellidos", nullable = false, length = 80)
    private String apellidos;

    @Column(name = "LecCorreo", nullable = false, length = 100)
    private String correo;

    @Column(name = "LecTipo", nullable = false, length = 15)
    private String tipo;

    @JdbcTypeCode(SqlTypes.TINYINT)
    @Column(name = "LecActivo", nullable = false)
    private Boolean activo = true;

    // Fecha del último cambio aplicado: un evento o token más viejo que esta fecha se ignora
    @Column(name = "LecActualizadoEn", nullable = false)
    private LocalDateTime actualizadoEn;

    public LectorDto aDto() {
        return new LectorDto(usuCodigo, codigoUniversitario, dni, nombres, apellidos, correo, tipo, activo);
    }
}
