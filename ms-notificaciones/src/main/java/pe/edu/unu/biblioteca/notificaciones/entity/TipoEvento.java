package pe.edu.unu.biblioteca.notificaciones.entity;

// Mismos nombres que TipoEvento de ms-prestamos (contrato del evento)
public enum TipoEvento {
    PRESTAMO_REGISTRADO,
    PRESTAMO_POR_VENCER,
    DEVOLUCION_REGISTRADA,
    SANCION_GENERADA,
    RESERVA_REGISTRADA,
    RESERVA_VENCIDA;

    // Los 2 eventos de reserva llevan ResNumero; los otros 4 llevan PreCodigo
    public boolean esDeReserva() {
        return this == RESERVA_REGISTRADA || this == RESERVA_VENCIDA;
    }
}
