package pe.edu.unu.biblioteca.prestamos.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import pe.edu.unu.biblioteca.prestamos.entity.LibroCopia;

import java.util.Optional;

public interface LibroCopiaRepository extends JpaRepository<LibroCopia, Integer> {

    Optional<LibroCopia> findByIsbn(String isbn);

    // RN03 / CP-13: SELECT ... FOR UPDATE. Dos lectores que piden el último ejemplar a la vez
    // se atienden uno detrás del otro: el segundo ya ve el ejemplar en uso.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT l FROM LibroCopia l WHERE l.isbn = :isbn")
    Optional<LibroCopia> findByIsbnParaApartar(@Param("isbn") String isbn);
}
