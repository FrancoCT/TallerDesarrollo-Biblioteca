package pe.edu.unu.biblioteca.libros.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import pe.edu.unu.biblioteca.libros.entity.Libro;

import java.util.Optional;

public interface LibroRepository extends JpaRepository<Libro, Integer> {

    Optional<Libro> findByIsbn(String isbn);

    // RN03 / CP-13: descuento atómico en UNA sentencia; 0 filas = sin stock o dado de baja
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = "UPDATE Libro SET LibStockDisponible = LibStockDisponible - 1 " +
                   "WHERE LibCodigo = :id AND LibEstado = 1 AND LibStockDisponible > 0", nativeQuery = true)
    int descontarUno(@Param("id") Integer libCodigo);

    // Reposición: nunca supera el total; 0 filas = ya estaba completo
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = "UPDATE Libro SET LibStockDisponible = LibStockDisponible + 1 " +
                   "WHERE LibCodigo = :id AND LibStockDisponible < LibStockTotal", nativeQuery = true)
    int reponerUno(@Param("id") Integer libCodigo);

    // CU-02: catálogo de libros activos por título, autor o ISBN y categoría opcional.
    // La colación de la BD ignora mayúsculas y tildes; @EntityGraph trae la categoría sin N+1.
    String FILTRO_CATALOGO = "FROM Libro l WHERE l.estado = true " +
            "AND (:categoria IS NULL OR l.categoria.codigo = :categoria) " +
            "AND (:q IS NULL OR l.titulo LIKE CONCAT('%', :q, '%') " +
            "OR l.autor LIKE CONCAT('%', :q, '%') OR l.isbn LIKE CONCAT('%', :q, '%'))";

    @EntityGraph(attributePaths = "categoria")
    @Query(value = "SELECT l " + FILTRO_CATALOGO, countQuery = "SELECT COUNT(l) " + FILTRO_CATALOGO)
    Page<Libro> buscarCatalogo(@Param("q") String q, @Param("categoria") Integer catCodigo, Pageable pageable);

    boolean existsByIsbn(String isbn);

    boolean existsByIsbnAndCodigoNot(String isbn, Integer codigo);

    // RN08: editar el total o dar de baja bloquea la fila (SELECT ... FOR UPDATE) frente a un préstamo simultáneo
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT l FROM Libro l WHERE l.codigo = :id")
    Optional<Libro> findByIdParaActualizar(@Param("id") Integer libCodigo);
}
