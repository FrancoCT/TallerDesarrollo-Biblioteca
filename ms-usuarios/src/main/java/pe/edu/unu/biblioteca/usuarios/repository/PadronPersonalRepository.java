package pe.edu.unu.biblioteca.usuarios.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.edu.unu.biblioteca.usuarios.entity.PadronPersonal;

public interface PadronPersonalRepository extends JpaRepository<PadronPersonal, String> {
}
