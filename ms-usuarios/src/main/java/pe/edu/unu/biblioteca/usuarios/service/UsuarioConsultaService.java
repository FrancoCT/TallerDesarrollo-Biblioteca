package pe.edu.unu.biblioteca.usuarios.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.unu.biblioteca.usuarios.dto.UsuarioResponse;
import pe.edu.unu.biblioteca.usuarios.exception.DatoInvalidoException;
import pe.edu.unu.biblioteca.usuarios.exception.RecursoNoEncontradoException;
import pe.edu.unu.biblioteca.usuarios.repository.UsuarioRepository;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UsuarioConsultaService {

    private final UsuarioRepository usuarioRepository;

    public UsuarioResponse obtenerPorId(Integer usuCodigo) {
        return usuarioRepository.findById(usuCodigo)
                .map(UsuarioResponse::de)
                .orElseThrow(() -> new RecursoNoEncontradoException("USUARIO_NO_ENCONTRADO",
                        "No existe el usuario " + usuCodigo));
    }

    public UsuarioResponse obtenerPorCodigo(String codigoUniversitario) {
        if (!codigoUniversitario.matches("\\d{10}")) {
            throw new DatoInvalidoException("CODIGO_INVALIDO", "El código universitario debe tener exactamente 10 dígitos");
        }
        return usuarioRepository.findByCodigoUniversitario(codigoUniversitario)
                .map(UsuarioResponse::de)
                .orElseThrow(() -> new RecursoNoEncontradoException("USUARIO_NO_ENCONTRADO",
                        "No existe un usuario con el código " + codigoUniversitario));
    }
}
