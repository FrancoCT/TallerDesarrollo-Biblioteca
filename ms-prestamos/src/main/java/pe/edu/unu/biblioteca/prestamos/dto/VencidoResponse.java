package pe.edu.unu.biblioteca.prestamos.dto;

import java.time.LocalDate;

// CU-08: préstamo vencido con datos de contacto del lector
public record VencidoResponse(Integer preCodigo, Integer usuCodigo, String lector, String correo,
                              Integer libCodigo, String titulo, LocalDate fechaVencimiento, long diasAtraso) { }
