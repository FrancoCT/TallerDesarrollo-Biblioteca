package pe.edu.unu.biblioteca.usuarios.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import pe.edu.unu.biblioteca.usuarios.entity.TipoUsuario;
import pe.edu.unu.biblioteca.usuarios.entity.Usuario;

import java.util.List;
import java.util.Optional;

public interface UsuarioRepository extends JpaRepository<Usuario, Integer> {

    // CU-01 login (la collation de la BD no distingue mayúsculas)
    Optional<Usuario> findByCorreo(String correo);

    // Registro (¿ya tiene cuenta?) y mostrador del portal: GET /api/usuarios/codigo/{codigo}
    Optional<Usuario> findByCodigoUniversitario(String codigoUniversitario);

    // P4 (ULTIMO_BIBLIOTECARIO): bibliotecarios activos con SELECT ... FOR UPDATE. Si dos bibliotecarios
    // se desactivan uno al otro a la vez, la segunda transacción espera y ve el resultado de la primera.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<Usuario> findByTipoAndEstado(TipoUsuario tipo, Boolean estado);

    // CU-05: listar y buscar (tipo y texto opcionales)
    @Query("""
           select u from Usuario u
           where (:tipo is null or u.tipo = :tipo)
             and (:q is null
                  or u.codigoUniversitario like concat('%', :q, '%')
                  or u.dni like concat('%', :q, '%')
                  or u.nombres like concat('%', :q, '%')
                  or u.apellidos like concat('%', :q, '%'))
           order by u.apellidos, u.nombres
           """)
    List<Usuario> buscar(@Param("tipo") TipoUsuario tipo, @Param("q") String q);
}
