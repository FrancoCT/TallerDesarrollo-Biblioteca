package pe.edu.unu.biblioteca.libros.service;

import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.unu.biblioteca.libros.dto.CategoriaRequest;
import pe.edu.unu.biblioteca.libros.dto.CategoriaResponse;
import pe.edu.unu.biblioteca.libros.entity.Categoria;
import pe.edu.unu.biblioteca.libros.exception.RecursoNoEncontradoException;
import pe.edu.unu.biblioteca.libros.exception.ReglaNegocioException;
import pe.edu.unu.biblioteca.libros.repository.CategoriaRepository;

import java.util.List;

// RF04: gestión de categorías
@Service
@RequiredArgsConstructor
public class CategoriaService {

    private final CategoriaRepository categoriaRepository;

    @Transactional(readOnly = true)
    public List<CategoriaResponse> listar(boolean soloActivas) {
        List<Categoria> categorias = soloActivas
                ? categoriaRepository.findByEstadoTrueOrderByNombreAsc()
                : categoriaRepository.findAllByOrderByNombreAsc();
        return categorias.stream().map(CategoriaResponse::de).toList();
    }

    @Transactional
    public CategoriaResponse registrar(CategoriaRequest r) {
        String nombre = Textos.requerido(r.nombre(), "nombre", 3, 50);
        if (categoriaRepository.existsByNombre(nombre)) {
            throw duplicada(nombre);
        }
        Categoria categoria = new Categoria();
        categoria.setNombre(nombre);
        categoria.setDescripcion(Textos.opcional(r.descripcion(), "descripción", 200));
        categoria.setEstado(true);
        return CategoriaResponse.de(guardar(categoria));
    }

    @Transactional
    public CategoriaResponse actualizar(Integer id, CategoriaRequest r) {
        Categoria categoria = buscar(id);
        String nombre = Textos.requerido(r.nombre(), "nombre", 3, 50);
        if (categoriaRepository.existsByNombreAndCodigoNot(nombre, id)) {
            throw duplicada(nombre);
        }
        categoria.setNombre(nombre);
        categoria.setDescripcion(Textos.opcional(r.descripcion(), "descripción", 200));
        return CategoriaResponse.de(guardar(categoria));
    }

    // Inactiva: no admite libros nuevos; los libros existentes se mantienen
    @Transactional
    public CategoriaResponse cambiarEstado(Integer id, boolean activo) {
        Categoria categoria = buscar(id);
        categoria.setEstado(activo);
        return CategoriaResponse.de(categoria);
    }

    private Categoria buscar(Integer id) {
        return categoriaRepository.findById(id).orElseThrow(() ->
                new RecursoNoEncontradoException("CATEGORIA_NO_ENCONTRADA", "No existe la categoría con código " + id));
    }

    // saveAndFlush: un nombre registrado a la vez por otra petición responde 409 y no 500
    private Categoria guardar(Categoria categoria) {
        try {
            return categoriaRepository.saveAndFlush(categoria);
        } catch (DataIntegrityViolationException e) {
            throw duplicada(categoria.getNombre());
        }
    }

    private ReglaNegocioException duplicada(String nombre) {
        return new ReglaNegocioException("CATEGORIA_DUPLICADA", "Ya existe la categoría " + nombre);
    }
}
