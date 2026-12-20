package pe.edu.unu.biblioteca.usuarios.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.edu.unu.biblioteca.usuarios.entity.Padron;

public interface PadronRepository extends JpaRepository<Padron, String> {
}
