package pe.edu.unu.biblioteca.prestamos.dto;

// Mostrador: el lector (de la copia local) y su situación en UNA respuesta.
// Así el bibliotecario atiende devoluciones aunque ms-usuarios esté apagado.
public record AtencionResponse(LectorDto lector, MisPrestamosResponse situacion) { }
