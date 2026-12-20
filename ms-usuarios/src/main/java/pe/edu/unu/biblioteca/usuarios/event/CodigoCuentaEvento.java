package pe.edu.unu.biblioteca.usuarios.event;

import pe.edu.unu.biblioteca.usuarios.entity.Usuario;
import pe.edu.unu.biblioteca.usuarios.entity.Verificacion;

import java.time.LocalDateTime;
import java.util.UUID;

// Pide a ms-notificaciones que envíe un código de 6 dígitos por correo (clave cuenta.*).
// ms-usuarios no envía correos: ese es el trabajo de ms-notificaciones.
public record CodigoCuentaEvento(
        String eventoId,
        String tipo,               // CODIGO_VERIFICACION | CODIGO_RECUPERACION | CODIGO_ACTIVACION
        LocalDateTime fecha,
        Integer usuCodigo,
        String correo,
        String nombreLector,
        String codigo,
        Integer minutosVigencia
) implements EventoSaliente {

    public static CodigoCuentaEvento de(Verificacion.Proposito proposito, Usuario u, String codigo,
                                        int minutosVigencia, LocalDateTime fecha) {
        String tipo = switch (proposito) {
            case REGISTRO -> "CODIGO_VERIFICACION";
            case RECUPERACION -> "CODIGO_RECUPERACION";
            case ACTIVACION -> "CODIGO_ACTIVACION";   // un bibliotecario dio de alta la cuenta
        };
        return new CodigoCuentaEvento(UUID.randomUUID().toString(), tipo, fecha, u.getCodigo(), u.getCorreo(),
                u.getNombres() + " " + u.getApellidos(), codigo, minutosVigencia);
    }

    @Override
    public String routingKey() {
        // cuenta.codigo-verificacion | cuenta.codigo-recuperacion | cuenta.codigo-activacion
        return "cuenta." + tipo.toLowerCase().replace('_', '-');
    }
}
