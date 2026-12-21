package pe.edu.unu.biblioteca.prestamos.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

// Copia local de un libro de ms-libros (rediseño, fase 5). La actualizan los eventos libro.*.
@Entity
@Table(name = "LibroCopia")
@Getter
@Setter
@NoArgsConstructor
public class LibroCopia {

    @Id
    @Column(name = "LibCodigo")
    private Integer libCodigo;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "LibIsbn", nullable = false, length = 13, unique = true)
    private String isbn;

    @Column(name = "LibTitulo", nullable = false, length = 150)
    private String titulo;

    @Column(name = "LibAutor", nullable = false, length = 100)
    private String autor;

    @Column(name = "LibUbicacion", length = 20)
    private String ubicacion;

    @Column(name = "LibStockTotal", nullable = false)
    private Short stockTotal;

    @JdbcTypeCode(SqlTypes.TINYINT)
    @Column(name = "LibEstado", nullable = false)
    private Boolean activo = true;

    @Column(name = "LibActualizado", nullable = false)
    private LocalDateTime actualizado;
}
