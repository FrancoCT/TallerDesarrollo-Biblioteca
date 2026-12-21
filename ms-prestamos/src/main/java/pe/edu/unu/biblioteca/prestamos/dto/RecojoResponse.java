package pe.edu.unu.biblioteca.prestamos.dto;

import java.time.LocalDateTime;

// Lo que ve el bibliotecario para verificar la identidad antes de entregar (CU-12, RN10)
public record RecojoResponse(
        Integer preCodigo,
        String codigoRecojo,
        String estado,
        LocalDateTime fechaLimiteRecojo,
        boolean vigente,
        Integer usuCodigo,
        String nombres,
        String apellidos,
        String codigoUniversitario,
        String dni,
        Integer libCodigo,
        String tituloLibro,
        String ubicacion
) { }
