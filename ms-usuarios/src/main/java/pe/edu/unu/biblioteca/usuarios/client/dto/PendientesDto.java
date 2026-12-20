package pe.edu.unu.biblioteca.usuarios.client.dto;

// Respuesta de ms-prestamos: GET /api/prestamos/usuario/{id}/pendientes
public record PendientesDto(Integer usuCodigo, long prestamosActivos, long reservasPendientes) { }
