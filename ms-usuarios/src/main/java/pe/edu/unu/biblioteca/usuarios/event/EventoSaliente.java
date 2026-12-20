package pe.edu.unu.biblioteca.usuarios.event;

// Todo evento que ms-usuarios publica en el exchange biblioteca.eventos
public interface EventoSaliente {
    String eventoId();
    String tipo();
    Integer usuCodigo();
    String routingKey();
}
