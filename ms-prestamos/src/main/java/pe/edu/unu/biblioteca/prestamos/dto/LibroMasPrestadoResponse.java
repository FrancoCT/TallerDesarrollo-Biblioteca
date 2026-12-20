package pe.edu.unu.biblioteca.prestamos.dto;

// CU-09: fila del reporte
public record LibroMasPrestadoResponse(Integer libCodigo, String titulo, long veces) { }
