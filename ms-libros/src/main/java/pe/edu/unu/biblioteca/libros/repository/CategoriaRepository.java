package pe.edu.unu.biblioteca.libros.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.edu.unu.biblioteca.libros.entity.Categoria;

import java.util.List;

public interface CategoriaRepository extends JpaRepository<Categoria, Integer> {

    // La colación de la BD no distingue mayúsculas ni tildes: "PROGRAMACION" = "Programación"
    boolean existsByNombre(String nombre);

    boolean existsByNombreAndCodigoNot(String nombre, Integer codigo);

    List<Categoria> findAllByOrderByNombreAsc();

    List<Categoria> findByEstadoTrueOrderByNombreAsc();
}
