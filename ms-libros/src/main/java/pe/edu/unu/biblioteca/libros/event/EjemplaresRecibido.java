package pe.edu.unu.biblioteca.libros.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.LocalDateTime;

// ejemplares.actualizados de ms-prestamos: cuántos ejemplares de un libro están en uso (número absoluto)
@JsonIgnoreProperties(ignoreUnknown = true)
public record EjemplaresRecibido(String eventoId, String tipo, LocalDateTime fecha, Integer libCodigo, Integer enUso) {

    public boolean esValido() {
        return libCodigo != null && libCodigo > 0 && fecha != null && enUso != null && enUso >= 0 && enUso <= 999;
    }
}
