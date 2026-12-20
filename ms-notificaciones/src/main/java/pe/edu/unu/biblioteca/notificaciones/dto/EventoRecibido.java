package pe.edu.unu.biblioteca.notificaciones.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.LocalDate;
import java.time.LocalDateTime;

// Evento que publica ms-prestamos (EventoNotificacion) o ms-usuarios (CodigoCuentaEvento): los campos que
// no aplican llegan en null.
// tipo es String para poder detectar (y mandar a la DLQ) un tipo desconocido.
@JsonIgnoreProperties(ignoreUnknown = true)
public record EventoRecibido(
        String eventoId,
        String tipo,
        LocalDateTime fecha,
        Integer usuCodigo,
        String correo,
        String nombreLector,
        Integer preCodigo,
        String resNumero,
        String tituloLibro,
        LocalDate fechaVencimiento,
        Integer diasRetraso,
        LocalDate fechaFinSancion,
        LocalDateTime fechaLimiteReserva,
        String codigo,              // solo eventos de cuenta
        Integer minutosVigencia
) {
}
