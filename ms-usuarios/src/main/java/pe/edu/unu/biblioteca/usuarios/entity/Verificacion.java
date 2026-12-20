package pe.edu.unu.biblioteca.usuarios.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

// Código de 6 dígitos pendiente de un usuario (solo su hash). Mientras exista uno de REGISTRO o de ACTIVACION,
// la cuenta no está verificada y no puede iniciar sesión.
@Entity
@Table(name = "Verificacion")
@Getter
@Setter
@NoArgsConstructor
public class Verificacion {

    public enum Proposito { REGISTRO, RECUPERACION, ACTIVACION }

    @Id
    @Column(name = "UsuCodigo")
    private Integer usuCodigo;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "VerProposito", nullable = false, length = 12)
    private Proposito proposito;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "VerCodigoHash", nullable = false, length = 60)
    private String codigoHash;

    @Column(name = "VerExpira", nullable = false)
    private LocalDateTime expira;

    @JdbcTypeCode(SqlTypes.TINYINT)
    @Column(name = "VerIntentos", nullable = false)
    private Integer intentos = 0;

    @Column(name = "VerEnviado", nullable = false)
    private LocalDateTime enviado;
}
