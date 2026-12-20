package pe.edu.unu.biblioteca.prestamos.lector;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.unu.biblioteca.prestamos.dto.LectorDto;
import pe.edu.unu.biblioteca.prestamos.entity.Lector;
import pe.edu.unu.biblioteca.prestamos.exception.RecursoNoEncontradoException;
import pe.edu.unu.biblioteca.prestamos.repository.LectorRepository;

import java.time.LocalDateTime;
import java.time.ZoneId;

// Reemplaza al antiguo cliente Feign de ms-usuarios: los datos del lector se leen de la copia local.
// La copia se mantiene con dos fuentes, ninguna de las cuales es una llamada a ms-usuarios:
//   1) los eventos usuario.* (registro, edición, activación y desactivación)
//   2) el JWT de cada petición de un lector (si se perdió un evento, la copia se completa sola)
@Slf4j
@Service
@RequiredArgsConstructor
public class LectorService {

    private static final ZoneId ZONA = ZoneId.of("America/Lima");

    private final LectorRepository repositorio;

    @Transactional(readOnly = true)
    public LectorDto obtenerPorCodigo(String codigoUniversitario) {
        return repositorio.findByCodigoUniversitario(codigoUniversitario)
                .map(Lector::aDto)
                .orElseThrow(() -> new RecursoNoEncontradoException("USUARIO_NO_ENCONTRADO",
                        "No existe un lector con el código " + codigoUniversitario));
    }

    @Transactional(readOnly = true)
    public LectorDto obtenerPorId(Integer usuCodigo) {
        return repositorio.findById(usuCodigo)
                .map(Lector::aDto)
                .orElseThrow(() -> new RecursoNoEncontradoException("USUARIO_NO_ENCONTRADO",
                        "No existe el usuario " + usuCodigo));
    }

    // Evento de ms-usuarios: trae el estado completo, así que reemplaza la copia (si no es más viejo que ella)
    @Transactional
    public void aplicar(UsuarioEventoRecibido e) {
        Lector l = repositorio.findById(e.usuCodigo()).orElse(null);
        if (l != null && e.fecha().isBefore(l.getActualizadoEn())) {
            log.info("Evento {} del usuario {} ignorado: es anterior a la copia local", e.tipo(), e.usuCodigo());
            return;
        }
        if (l == null) {
            l = new Lector();
            l.setUsuCodigo(e.usuCodigo());
        }
        l.setCodigoUniversitario(e.codigoUniversitario());
        l.setDni(e.dni());
        l.setNombres(e.nombres());
        l.setApellidos(e.apellidos());
        l.setCorreo(e.correo());
        l.setTipo(e.tipoUsuario());
        l.setActivo(e.activo());
        l.setActualizadoEn(e.fecha());
        repositorio.save(l);
        log.info("Copia local del usuario {} actualizada por {}", e.usuCodigo(), e.tipo());
    }

    // JWT de un lector: crea la copia si falta y refresca nombre/correo si el token es más nuevo.
    // NUNCA cambia "activo": un token emitido antes de una desactivación no debe reactivar al lector.
    @Transactional
    public void sincronizarDesdeToken(Jwt jwt) {
        String nombres = jwt.getClaimAsString("nombres");
        String apellidos = jwt.getClaimAsString("apellidos");
        String correo = jwt.getClaimAsString("correo");
        String codigo = jwt.getClaimAsString("codigoUniversitario");
        if (nombres == null || apellidos == null || correo == null || codigo == null || jwt.getIssuedAt() == null) {
            return;   // token de una versión anterior de ms-usuarios: no trae los datos
        }
        Integer usuCodigo = Integer.valueOf(jwt.getSubject());
        LocalDateTime emitido = LocalDateTime.ofInstant(jwt.getIssuedAt(), ZONA);

        Lector l = repositorio.findById(usuCodigo).orElse(null);
        if (l == null) {
            l = new Lector();
            l.setUsuCodigo(usuCodigo);
            l.setActivo(true);   // ms-usuarios solo entrega tokens a cuentas activas
        } else if (!emitido.isAfter(l.getActualizadoEn())) {
            return;              // la copia ya es igual o más nueva que el token
        } else if (codigo.equals(l.getCodigoUniversitario()) && nombres.equals(l.getNombres())
                && apellidos.equals(l.getApellidos()) && correo.equals(l.getCorreo())
                && jwt.getClaimAsString("rol").equals(l.getTipo())) {
            return;              // sin cambios: no se escribe en la BD
        }
        l.setCodigoUniversitario(codigo);
        l.setNombres(nombres);
        l.setApellidos(apellidos);
        l.setCorreo(correo);
        l.setTipo(jwt.getClaimAsString("rol"));
        l.setActualizadoEn(emitido);
        repositorio.save(l);
    }
}
