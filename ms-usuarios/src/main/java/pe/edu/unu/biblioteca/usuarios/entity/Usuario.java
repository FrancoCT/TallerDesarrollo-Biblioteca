package pe.edu.unu.biblioteca.usuarios.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

@Entity
@Table(name = "Usuario")
@Getter
@Setter
@NoArgsConstructor
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "UsuCodigo")
    private Integer codigo;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "UsuCodigoUniversitario", nullable = false, unique = true, length = 10)
    private String codigoUniversitario;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "UsuDni", nullable = false, unique = true, length = 8)
    private String dni;

    @Column(name = "UsuNombres", nullable = false, length = 60)
    private String nombres;

    @Column(name = "UsuApellidos", nullable = false, length = 80)
    private String apellidos;

    @Column(name = "UsuCorreo", nullable = false, unique = true, length = 100)
    private String correo;

    // Hash BCrypt (RNF05). Nunca se devuelve en las respuestas.
    @Column(name = "UsuPassword", nullable = false, length = 100)
    private String password;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "UsuTipo", nullable = false, length = 15)
    private TipoUsuario tipo;

    // 1 = activo, 0 = inactivo
    @JdbcTypeCode(SqlTypes.TINYINT)
    @Column(name = "UsuEstado", nullable = false)
    private Boolean estado = true;

    // 1 = debe cambiar la contraseña inicial en su primer ingreso
    @JdbcTypeCode(SqlTypes.TINYINT)
    @Column(name = "UsuDebeCambiarPassword", nullable = false)
    private Boolean debeCambiarPassword = true;

    @JdbcTypeCode(SqlTypes.TINYINT)
    @Column(name = "UsuIntentosFallidos", nullable = false)
    private Integer intentosFallidos = 0;

    @Column(name = "UsuBloqueadoHasta")
    private LocalDateTime bloqueadoHasta;

    @Column(name = "UsuFechaRegistro", nullable = false)
    private LocalDateTime fechaRegistro;

    @PrePersist
    void alCrear() {
        if (fechaRegistro == null) {
            fechaRegistro = LocalDateTime.now().withNano(0);
        }
    }
}
