package pe.edu.unu.biblioteca.libros.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "Libro")
@Getter
@Setter
@NoArgsConstructor
public class Libro {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "LibCodigo")
    private Integer codigo;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "CatCodigo", nullable = false)
    private Categoria categoria;

    // CHAR(13): ISBN-13 con dígito verificador (CP-08, lo valida también la BD)
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "LibIsbn", nullable = false, length = 13, unique = true)
    private String isbn;

    @Column(name = "LibTitulo", nullable = false, length = 150)
    private String titulo;

    @Column(name = "LibAutor", nullable = false, length = 100)
    private String autor;

    @Column(name = "LibEditorial", length = 80)
    private String editorial;

    @Column(name = "LibAnio", nullable = false)
    private Short anio;

    @Column(name = "LibStockTotal", nullable = false)
    private Short stockTotal;

    // RN03: 0 <= disponible <= total; solo lo modifica ms-prestamos con UPDATE condicional
    @Column(name = "LibStockDisponible", nullable = false)
    private Short stockDisponible;

    @Column(name = "LibUbicacion", length = 20)
    private String ubicacion;

    // TINYINT: 1 = activo, 0 = dado de baja
    @JdbcTypeCode(SqlTypes.TINYINT)
    @Column(name = "LibEstado", nullable = false)
    private Boolean estado = true;
}
