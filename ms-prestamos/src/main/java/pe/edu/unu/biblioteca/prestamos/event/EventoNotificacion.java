package pe.edu.unu.biblioteca.prestamos.event;

import pe.edu.unu.biblioteca.prestamos.dto.LectorDto;
import pe.edu.unu.biblioteca.prestamos.entity.Prestamo;
import pe.edu.unu.biblioteca.prestamos.entity.Sancion;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

// Evento único para ms-notificaciones (contrato del informe): los campos que no aplican van en null
public record EventoNotificacion(
        String eventoId,               // UUID para idempotencia (RNF09)
        TipoEvento tipo,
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
        LocalDateTime fechaLimiteReserva
) implements EventoDeSalida {
    private static String nombre(LectorDto l) {
        return l.nombres() + " " + l.apellidos();
    }

    private static String id() {
        return UUID.randomUUID().toString();
    }

    // Id determinístico (RNF09): si una tarea programada corre dos veces, el evento repetido tiene el mismo id
    private static String idFijo(String clave) {
        return UUID.nameUUIDFromBytes(clave.getBytes(StandardCharsets.UTF_8)).toString();
    }

    public static EventoNotificacion prestamoRegistrado(Prestamo p, LectorDto l, String titulo, LocalDateTime fecha) {
        return new EventoNotificacion(id(), TipoEvento.PRESTAMO_REGISTRADO, fecha, l.usuCodigo(), l.correo(), nombre(l),
                p.getCodigo(), null, titulo, p.getFechaVencimiento(), null, null, null);
    }

    public static EventoNotificacion prestamoPorVencer(Prestamo p, LectorDto l, String titulo, LocalDateTime fecha) {
        String id = idFijo("PRESTAMO_POR_VENCER-" + p.getCodigo() + "-" + p.getFechaVencimiento());
        return new EventoNotificacion(id, TipoEvento.PRESTAMO_POR_VENCER, fecha, l.usuCodigo(), l.correo(), nombre(l),
                p.getCodigo(), null, titulo, p.getFechaVencimiento(), null, null, null);
    }

    public static EventoNotificacion devolucionRegistrada(Prestamo p, LectorDto l, String titulo, LocalDateTime fecha) {
        return new EventoNotificacion(id(), TipoEvento.DEVOLUCION_REGISTRADA, fecha, l.usuCodigo(), l.correo(), nombre(l),
                p.getCodigo(), null, titulo, p.getFechaVencimiento(), p.getDiasRetraso().intValue(), null, null);
    }

    public static EventoNotificacion sancionGenerada(Prestamo p, Sancion s, LectorDto l, String titulo, LocalDateTime fecha) {
        return new EventoNotificacion(id(), TipoEvento.SANCION_GENERADA, fecha, l.usuCodigo(), l.correo(), nombre(l),
                p.getCodigo(), null, titulo, p.getFechaVencimiento(), p.getDiasRetraso().intValue(), s.getFechaFin(), null);
    }

    // Contrato sin cambios para ms-notificaciones: la solicitud viaja como RESERVA_* con resNumero = código de recojo
    public static EventoNotificacion solicitudRegistrada(Prestamo p, LectorDto l, String titulo, LocalDateTime fecha) {
        return new EventoNotificacion(id(), TipoEvento.RESERVA_REGISTRADA, fecha, l.usuCodigo(), l.correo(), nombre(l),
                p.getCodigo(), p.getCodigoRecojo(), titulo, null, null, null, p.getFechaLimiteRecojo());
    }

    public static EventoNotificacion solicitudVencida(Prestamo p, LectorDto l, String titulo, LocalDateTime fecha) {
        String id = idFijo("RESERVA_VENCIDA-" + p.getCodigoRecojo());
        return new EventoNotificacion(id, TipoEvento.RESERVA_VENCIDA, fecha, l.usuCodigo(), l.correo(), nombre(l),
                p.getCodigo(), p.getCodigoRecojo(), titulo, null, null, null, p.getFechaLimiteRecojo());
    }
}
