package pe.edu.unu.biblioteca.usuarios.event;

import pe.edu.unu.biblioteca.usuarios.entity.Usuario;
import pe.edu.unu.biblioteca.usuarios.entity.Verificacion;

import java.time.LocalDateTime;
import java.util.UUID;

// Pide a ms-notificaciones que envíe un código de 6 dígitos por correo (clave cuenta.*).
// ms-usuarios no envía correos: ese es el trabajo de ms-notificaciones.
public record CodigoCuentaEvento(
        String eventoId,
        String tipo,               // CODIGO_VERIFICACION | CODIGO_RECUPERACION
        LocalDateTime fecha,
        Integer usuCodigo,
        String correo,
        String nombreLector,
        String codigo,
        Integer minutosVigencia
) implements EventoSaliente {

    public static CodigoCuentaEvento de(Verificacion.Proposito proposito, Usuario u, String codigo,
                                        int minutosVigencia, LocalDateTime fecha) {
        String tipo = proposito == Verificacion.Proposito.REGISTRO ? "CODIGO_VERIFICACION" : "CODIGO_RECUPERACION";
        return new CodigoCuentaEvento(UUID.randomUUID().toString(), tipo, fecha, u.getCodigo(), u.getCorreo(),
                u.getNombres() + " " + u.getApellidos(), codigo, minutosVigencia);
    }

    @Override
    public String routingKey() {
        return "CODIGO_VERIFICACION".equals(tipo) ? "cuenta.codigo-verificacion" : "cuenta.codigo-recuperacion";
    }
}
