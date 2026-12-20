package pe.edu.unu.biblioteca.prestamos.dto;

// RN08: lo que ms-usuarios necesita saber antes de desactivar a un lector
public record PendientesResponse(Integer usuCodigo, long prestamosActivos, long reservasPendientes) {
    public boolean tienePendientes() {
        return prestamosActivos > 0 || reservasPendientes > 0;
    }
}
