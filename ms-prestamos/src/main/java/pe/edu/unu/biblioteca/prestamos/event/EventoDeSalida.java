package pe.edu.unu.biblioteca.prestamos.event;

// Todo evento que sale por el outbox (EventoSalida): su id para idempotencia y su tipo (que da la routing key)
public interface EventoDeSalida {
    String eventoId();

    TipoEvento tipo();
}
