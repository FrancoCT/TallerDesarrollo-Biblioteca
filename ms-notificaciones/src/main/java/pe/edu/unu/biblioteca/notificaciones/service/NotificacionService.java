package pe.edu.unu.biblioteca.notificaciones.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import pe.edu.unu.biblioteca.notificaciones.dto.EventoRecibido;
import pe.edu.unu.biblioteca.notificaciones.entity.EstadoNotificacion;
import pe.edu.unu.biblioteca.notificaciones.entity.Notificacion;
import pe.edu.unu.biblioteca.notificaciones.entity.TipoEvento;
import pe.edu.unu.biblioteca.notificaciones.repository.NotificacionRepository;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.regex.Pattern;

// Procesa un evento (CU-10): valida, aplica idempotencia (CP-16), envía el correo y registra el resultado.
// Cada paso de BD es una transacción corta; el envío SMTP queda fuera de toda transacción.
@Slf4j
@Service
public class NotificacionService {

    public static final int MAX_INTENTOS = 3;

    private static final ZoneId ZONA = ZoneId.of("America/Lima");
    // Mismas reglas que los CHECK de la tabla Notificacion
    private static final Pattern UUID = Pattern.compile("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$");
    private static final Pattern CORREO = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Pattern RES_NUMERO = Pattern.compile("^R-[0-9]{6}$");
    private static final Pattern CODIGO_CUENTA = Pattern.compile("^[0-9]{6}$");
    static final String CODIGO_OCULTO = "******";
    private static final int MAX_CORREO = 100;

    private final NotificacionRepository repositorio;
    private final JavaMailSender mailSender;
    private final PlantillaCorreo plantilla;
    private final TransactionTemplate transaccion;
    private final String remitente;

    public NotificacionService(NotificacionRepository repositorio, JavaMailSender mailSender,
                               PlantillaCorreo plantilla, TransactionTemplate transaccion,
                               @Value("${notificaciones.remitente}") String remitente) {
        this.repositorio = repositorio;
        this.mailSender = mailSender;
        this.plantilla = plantilla;
        this.transaccion = transaccion;
        this.remitente = remitente;
    }

    public void procesar(EventoRecibido evento) {
        TipoEvento tipo = validar(evento);
        PlantillaCorreo.Correo correo = plantilla.armar(tipo, evento);
        Notificacion notificacion = obtenerRegistro(evento, tipo, correo);
        if (notificacion != null) {
            enviar(notificacion, correo.mensaje());
        }
    }

    // Matriz de validaciones: un evento inválido va directo a la DLQ, sin reintentos
    private TipoEvento validar(EventoRecibido e) {
        if (e.eventoId() == null || !UUID.matcher(e.eventoId()).matches()) {
            throw rechazo(e, "eventoId ausente o no es un UUID");
        }
        TipoEvento tipo;
        try {
            tipo = TipoEvento.valueOf(String.valueOf(e.tipo()));
        } catch (IllegalArgumentException ex) {
            throw rechazo(e, "tipo desconocido: " + e.tipo());
        }
        if (e.usuCodigo() == null || e.usuCodigo() <= 0) {
            throw rechazo(e, "usuCodigo debe ser mayor que 0");
        }
        if (e.correo() == null || e.correo().length() > MAX_CORREO || !CORREO.matcher(e.correo()).matches()) {
            throw rechazo(e, "correo inválido: " + e.correo());
        }
        if (tipo.esDeCuenta()) {
            if (e.codigo() == null || !CODIGO_CUENTA.matcher(e.codigo()).matches()) {
                throw rechazo(e, "evento de cuenta sin código de 6 dígitos");
            }
        } else if (tipo.esDeReserva()) {
            if (e.resNumero() == null || !RES_NUMERO.matcher(e.resNumero()).matches()) {
                throw rechazo(e, "evento de reserva sin resNumero válido");
            }
        } else if (e.preCodigo() == null || e.preCodigo() <= 0) {
            throw rechazo(e, "evento de préstamo sin preCodigo");
        }
        return tipo;
    }

    private static AmqpRejectAndDontRequeueException rechazo(EventoRecibido e, String motivo) {
        log.warn("Evento inválido {} enviado a la DLQ: {}", e.eventoId(), motivo);
        return new AmqpRejectAndDontRequeueException("Evento inválido: " + motivo);
    }

    // Idempotencia (RNF09, CP-16). Devuelve null si el evento ya fue procesado.
    private Notificacion obtenerRegistro(EventoRecibido e, TipoEvento tipo, PlantillaCorreo.Correo correo) {
        Optional<Notificacion> existente = buscar(e.eventoId());
        if (existente.isPresent()) {
            if (existente.get().getEstado() != EstadoNotificacion.PENDIENTE) {
                log.info("Evento duplicado {} descartado", e.eventoId());
                return null;
            }
            return existente.get();   // un intento anterior falló: se reutiliza el registro
        }

        Notificacion n = new Notificacion();
        n.setEventoId(e.eventoId());
        n.setUsuCodigo(e.usuCodigo());
        n.setPreCodigo(tipo.esDeReserva() || tipo.esDeCuenta() ? null : e.preCodigo());
        n.setResNumero(tipo.esDeReserva() ? e.resNumero() : null);
        n.setTipo(tipo);
        n.setCorreo(e.correo());
        n.setAsunto(correo.asunto());
        // El código de la cuenta es un secreto: va en el correo, pero el historial lo guarda oculto
        n.setMensaje(tipo.esDeCuenta() ? correo.mensaje().replace(e.codigo(), CODIGO_OCULTO) : correo.mensaje());
        n.setEstado(EstadoNotificacion.PENDIENTE);
        n.setIntentos(0);
        n.setFechaCreacion(ahora());
        try {
            return transaccion.execute(s -> repositorio.saveAndFlush(n));
        } catch (DataIntegrityViolationException ex) {
            // Dos entregas simultáneas del mismo evento: la otra ya insertó el registro
            if (buscar(e.eventoId()).isPresent()) {
                log.info("Evento duplicado {} descartado", e.eventoId());
                return null;
            }
            log.warn("Evento {} rechazado por la BD: {}", e.eventoId(), ex.getMostSpecificCause().getMessage());
            throw new AmqpRejectAndDontRequeueException("Evento rechazado por la BD", ex);
        }
    }

    // Envío SMTP con hasta 3 intentos (CP-17)
    private void enviar(Notificacion n, String texto) {
        if (n.getIntentos() >= MAX_INTENTOS) {   // intentos ya agotados en una entrega anterior
            marcarFallido(n);
        }
        n.setIntentos(n.getIntentos() + 1);
        try {
            SimpleMailMessage mensaje = new SimpleMailMessage();
            mensaje.setFrom(remitente);
            mensaje.setTo(n.getCorreo());
            mensaje.setSubject(n.getAsunto());
            mensaje.setText(texto);
            mailSender.send(mensaje);
        } catch (MailException ex) {
            log.warn("Intento {}/{} de envío del evento {} falló: {}", n.getIntentos(), MAX_INTENTOS,
                    n.getEventoId(), ex.getMessage());
            if (n.getIntentos() >= MAX_INTENTOS) {
                marcarFallido(n);
            }
            guardar(n);   // sigue PENDIENTE: se relanza para que Spring reintente
            throw ex;
        }
        n.setEstado(EstadoNotificacion.ENVIADO);
        n.setFechaEnvio(ahora());
        guardar(n);
        log.info("Correo del evento {} ({}) enviado a {} en el intento {}", n.getEventoId(), n.getTipo(),
                n.getCorreo(), n.getIntentos());
    }

    // Agotó los intentos: FALLIDO y el mensaje pasa a notificaciones.dlq
    private void marcarFallido(Notificacion n) {
        n.setEstado(EstadoNotificacion.FALLIDO);
        guardar(n);
        log.error("Evento {} FALLIDO tras {} intentos: el mensaje pasa a notificaciones.dlq",
                n.getEventoId(), n.getIntentos());
        throw new AmqpRejectAndDontRequeueException("Notificación " + n.getEventoId() + " FALLIDA tras "
                + MAX_INTENTOS + " intentos");
    }

    private Optional<Notificacion> buscar(String eventoId) {
        return transaccion.execute(s -> repositorio.findByEventoId(eventoId));
    }

    private void guardar(Notificacion n) {
        transaccion.executeWithoutResult(s -> repositorio.save(n));
    }

    private static LocalDateTime ahora() {
        return LocalDateTime.now(ZONA).truncatedTo(ChronoUnit.SECONDS);
    }
}
