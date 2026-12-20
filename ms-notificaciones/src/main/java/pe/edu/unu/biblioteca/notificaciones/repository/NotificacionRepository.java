package pe.edu.unu.biblioteca.notificaciones.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.edu.unu.biblioteca.notificaciones.entity.Notificacion;

import java.util.Optional;

public interface NotificacionRepository extends JpaRepository<Notificacion, Integer> {

    Optional<Notificacion> findByEventoId(String eventoId);
}
