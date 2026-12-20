package pe.edu.unu.biblioteca.prestamos.repository;

// Proyección del reporte de libros más prestados (CU-09)
public interface LibroMasPrestado {
    Integer getLibCodigo();
    Long getVeces();
}
