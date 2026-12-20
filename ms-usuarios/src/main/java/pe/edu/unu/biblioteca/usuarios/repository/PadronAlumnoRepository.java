package pe.edu.unu.biblioteca.usuarios.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.edu.unu.biblioteca.usuarios.entity.PadronAlumno;

public interface PadronAlumnoRepository extends JpaRepository<PadronAlumno, String> {
}
