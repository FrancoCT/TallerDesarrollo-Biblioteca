package pe.edu.unu.biblioteca.prestamos.event;

// Tipos de evento y su clave de enrutamiento en el exchange biblioteca.eventos
public enum TipoEvento {
    PRESTAMO_REGISTRADO("prestamo.registrado"),
    PRESTAMO_POR_VENCER("prestamo.por-vencer"),
    DEVOLUCION_REGISTRADA("devolucion.registrada"),
    SANCION_GENERADA("sancion.generada"),
    RESERVA_REGISTRADA("reserva.registrada"),
    RESERVA_VENCIDA("reserva.vencida"),
    // Para ms-libros (no lo escucha ms-notificaciones): ejemplares en uso de un libro
    EJEMPLARES_ACTUALIZADOS("ejemplares.actualizados");

    private final String routingKey;

    TipoEvento(String routingKey) { this.routingKey = routingKey; }

    public String getRoutingKey() { return routingKey; }
}
