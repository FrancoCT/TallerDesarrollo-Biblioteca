package pe.edu.unu.biblioteca.libros.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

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

    // Lo que muestra el catálogo: total - en uso (nunca negativo). Se recalcula al cambiar cualquiera de los dos.
    @Column(name = "LibStockDisponible", nullable = false)
    private Short stockDisponible;

    // Rediseño (fase 5): ejemplares solicitados o prestados. Lo informa ms-prestamos (evento ejemplares.*),
    // que es el dueño de los préstamos; ms-libros ya no descuenta stock.
    @Column(name = "LibEnUso", nullable = false)
    private Short enUso = 0;

    @Column(name = "LibEnUsoActualizado")
    private LocalDateTime enUsoActualizado;

    // disponibles = total - en uso, sin bajar de 0 (si el total se redujo mientras había préstamos en curso)
    public void recalcularDisponibles() {
        stockDisponible = (short) Math.max(0, stockTotal - enUso);
    }

    @Column(name = "LibUbicacion", length = 20)
    private String ubicacion;

    // TINYINT: 1 = activo, 0 = dado de baja
    @JdbcTypeCode(SqlTypes.TINYINT)
    @Column(name = "LibEstado", nullable = false)
    private Boolean estado = true;
}
