package pe.edu.unu.biblioteca.prestamos.client.dto;

// Cuerpo de PATCH /api/libros/{id}/stock
public record StockRequest(String operacion) {
    public static StockRequest descontar() { return new StockRequest("DESCONTAR"); }
    public static StockRequest reponer()   { return new StockRequest("REPONER"); }
}
