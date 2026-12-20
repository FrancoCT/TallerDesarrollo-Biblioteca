package pe.edu.unu.biblioteca.usuarios.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.edu.unu.biblioteca.usuarios.entity.Verificacion;

public interface VerificacionRepository extends JpaRepository<Verificacion, Integer> {
}
