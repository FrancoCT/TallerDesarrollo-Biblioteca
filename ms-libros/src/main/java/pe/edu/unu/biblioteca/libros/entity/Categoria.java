package pe.edu.unu.biblioteca.libros.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "Categoria")
@Getter
@Setter
@NoArgsConstructor
public class Categoria {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "CatCodigo")
    private Integer codigo;

    @Column(name = "CatNombre", nullable = false, length = 50)
    private String nombre;

    @Column(name = "CatDescripcion", length = 200)
    private String descripcion;

    // TINYINT: 1 = activa, 0 = inactiva
    @JdbcTypeCode(SqlTypes.TINYINT)
    @Column(name = "CatEstado", nullable = false)
    private Boolean estado = true;
}
