package pe.edu.unu.biblioteca.prestamos.entity;

// Rediseño (fase 4): reserva y préstamo son un solo flujo.
//   SOLICITADO -> ACTIVO -> DEVUELTO | DEVUELTO_CON_RETRASO
//   SOLICITADO -> CANCELADO (el lector) | EXPIRADO (no recogió en 48 h)
public enum EstadoPrestamo {
    SOLICITADO, ACTIVO, DEVUELTO, DEVUELTO_CON_RETRASO, CANCELADO, EXPIRADO;

    // Ocupan cupo (RN01) y no se pueden repetir para el mismo libro (RN06)
    public static final java.util.List<EstadoPrestamo> EN_CURSO = java.util.List.of(SOLICITADO, ACTIVO);
}
