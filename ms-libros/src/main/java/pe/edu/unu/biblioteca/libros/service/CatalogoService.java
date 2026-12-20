package pe.edu.unu.biblioteca.libros.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.unu.biblioteca.libros.dto.LibroCatalogoResponse;
import pe.edu.unu.biblioteca.libros.dto.PaginaResponse;
import pe.edu.unu.biblioteca.libros.exception.DatoInvalidoException;
import pe.edu.unu.biblioteca.libros.repository.LibroRepository;

@Service
@RequiredArgsConstructor
public class CatalogoService {

    public static final int TAMANIO_PAGINA = 10;
    public static final int MIN_CARACTERES = 3;

    private final LibroRepository libroRepository;

    // CU-02 / RF05: solo libros activos, ordenados por título, de 10 en 10 (la página empieza en 0)
    @Transactional(readOnly = true)
    public PaginaResponse<LibroCatalogoResponse> buscar(String q, Integer catCodigo, int pagina) {
        if (pagina < 0) {
            throw new DatoInvalidoException("PARAMETRO_INVALIDO", "La página debe ser 0 o mayor");
        }
        // Sin texto (ausente o vacío) se listan todos los activos
        String texto = Textos.normalizar(q);
        if (texto != null && texto.isEmpty()) {
            texto = null;
        }
        if (texto != null && texto.length() < MIN_CARACTERES) {
            throw new DatoInvalidoException("TEXTO_MUY_CORTO", "Ingrese al menos 3 caracteres");
        }
        PageRequest pageable = PageRequest.of(pagina, TAMANIO_PAGINA, Sort.by("titulo"));
        return PaginaResponse.de(libroRepository.buscarCatalogo(texto, catCodigo, pageable), LibroCatalogoResponse::de);
    }
}
