package pe.edu.unu.biblioteca.usuarios.event;

import pe.edu.unu.biblioteca.usuarios.entity.Usuario;

import java.time.LocalDateTime;
import java.util.UUID;

// Evento que ms-usuarios publica en el exchange biblioteca.eventos cuando una cuenta cambia.
// Lleva el estado COMPLETO del usuario (no solo lo que cambió): quien lo recibe guarda su propia copia
// y nunca necesita llamar a ms-usuarios. Nunca lleva la contraseña.
public record UsuarioEvento(
        String eventoId,
        String tipo,                 // USUARIO_REGISTRADO | USUARIO_ACTUALIZADO | USUARIO_DESACTIVADO
        LocalDateTime fecha,         // sirve para descartar un evento más viejo que la copia
        Integer usuCodigo,
        String codigoUniversitario,
        String dni,
        String nombres,
        String apellidos,
        String correo,
        String tipoUsuario,          // ALUMNO | DOCENTE | BIBLIOTECARIO
        Boolean activo
) implements EventoSaliente {
    public enum Tipo {
        USUARIO_REGISTRADO("usuario.registrado"),
        USUARIO_ACTUALIZADO("usuario.actualizado"),
        USUARIO_DESACTIVADO("usuario.desactivado");

        private final String routingKey;

        Tipo(String routingKey) { this.routingKey = routingKey; }

        public String routingKey() { return routingKey; }
    }

    public static UsuarioEvento de(Tipo tipo, Usuario u, LocalDateTime fecha) {
        return new UsuarioEvento(UUID.randomUUID().toString(), tipo.name(), fecha, u.getCodigo(),
                u.getCodigoUniversitario(), u.getDni(), u.getNombres(), u.getApellidos(), u.getCorreo(),
                u.getTipo().name(), u.getEstado());
    }

    @Override
    public String routingKey() {
        return Tipo.valueOf(tipo).routingKey();
    }
}
