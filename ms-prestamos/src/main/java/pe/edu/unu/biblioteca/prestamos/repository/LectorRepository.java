package pe.edu.unu.biblioteca.prestamos.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.edu.unu.biblioteca.prestamos.entity.Lector;

import java.util.Optional;

public interface LectorRepository extends JpaRepository<Lector, Integer> {

    Optional<Lector> findByCodigoUniversitario(String codigoUniversitario);
}
