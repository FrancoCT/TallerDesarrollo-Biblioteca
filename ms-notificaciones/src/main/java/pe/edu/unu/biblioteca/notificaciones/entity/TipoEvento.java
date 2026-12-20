package pe.edu.unu.biblioteca.notificaciones.entity;

// Mismos nombres que TipoEvento de ms-prestamos y CodigoCuentaEvento de ms-usuarios (contrato del evento)
public enum TipoEvento {
    PRESTAMO_REGISTRADO,
    PRESTAMO_POR_VENCER,
    DEVOLUCION_REGISTRADA,
    SANCION_GENERADA,
    RESERVA_REGISTRADA,
    RESERVA_VENCIDA,
    // ms-usuarios (fase 3): código de 6 dígitos para verificar la cuenta, recuperar la contraseña o activar la
    // cuenta de un bibliotecario dado de alta por otro
    CODIGO_VERIFICACION,
    CODIGO_RECUPERACION,
    CODIGO_ACTIVACION;

    // Los 2 eventos de reserva llevan ResNumero; los 4 de préstamo llevan PreCodigo; los de cuenta, ninguno
    public boolean esDeReserva() {
        return this == RESERVA_REGISTRADA || this == RESERVA_VENCIDA;
    }

    public boolean esDeCuenta() {
        return this == CODIGO_VERIFICACION || this == CODIGO_RECUPERACION || this == CODIGO_ACTIVACION;
    }
}
