package pe.edu.unu.biblioteca.notificaciones.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mail.MailException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import pe.edu.unu.biblioteca.notificaciones.dto.EventoRecibido;
import pe.edu.unu.biblioteca.notificaciones.entity.EstadoNotificacion;
import pe.edu.unu.biblioteca.notificaciones.entity.Notificacion;
import pe.edu.unu.biblioteca.notificaciones.entity.TipoEvento;
import pe.edu.unu.biblioteca.notificaciones.repository.NotificacionRepository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class NotificacionServiceTest {

    static final String ID = "5f0c6c1e-1d2b-4c3a-9e8f-0a1b2c3d4e5f";

    NotificacionRepository repositorio;
    JavaMailSender mailSender;
    NotificacionService servicio;

    @BeforeEach
    void preparar() {
        repositorio = mock(NotificacionRepository.class);
        mailSender = mock(JavaMailSender.class);
        // Gestor de transacciones simulado: el TransactionTemplate ejecuta la acción directamente
        TransactionTemplate transaccion = new TransactionTemplate(mock(PlatformTransactionManager.class));
        servicio = new NotificacionService(repositorio, mailSender, new PlantillaCorreo(), transaccion,
                "biblioteca@unu.edu.pe");
        when(repositorio.findByEventoId(any())).thenReturn(Optional.empty());
        when(repositorio.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        when(repositorio.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    static EventoRecibido prestamo() {
        return new EventoRecibido(ID, "PRESTAMO_REGISTRADO", LocalDateTime.now(), 2, "ana.rios@gmail.com",
                "Ana Ríos", 15, null, "Clean Code", LocalDate.of(2026, 11, 13), null, null, null, null, null);
    }

    static Notificacion pendiente(int intentos) {
        Notificacion n = new Notificacion();
        n.setCodigo(9);
        n.setEventoId(ID);
        n.setUsuCodigo(2);
        n.setPreCodigo(15);
        n.setTipo(TipoEvento.PRESTAMO_REGISTRADO);
        n.setCorreo("ana.rios@gmail.com");
        n.setAsunto("Comprobante de préstamo N.º 15");
        n.setMensaje("Hola Ana Ríos");
        n.setEstado(EstadoNotificacion.PENDIENTE);
        n.setIntentos(intentos);
        n.setFechaCreacion(LocalDateTime.now());
        return n;
    }

    Notificacion guardada() {
        verify(repositorio).saveAndFlush(any());
        return mockingDetails(repositorio).getInvocations().stream()
                .filter(i -> i.getMethod().getName().equals("saveAndFlush"))
                .map(i -> (Notificacion) i.getArgument(0)).findFirst().orElseThrow();
    }

    @Test
    void eventoNuevoEnviaUnCorreoYQuedaEnviado() {
        servicio.procesar(prestamo());

        verify(mailSender, times(1)).send(any(SimpleMailMessage.class));
        Notificacion n = guardada();
        assertThat(n.getEstado()).isEqualTo(EstadoNotificacion.ENVIADO);
        assertThat(n.getIntentos()).isEqualTo(1);
        assertThat(n.getFechaEnvio()).isNotNull();
        assertThat(n.getAsunto()).isEqualTo("Comprobante de préstamo N.º 15");
        assertThat(n.getPreCodigo()).isEqualTo(15);
        assertThat(n.getResNumero()).isNull();
    }

    @Test
    void cp16EventoYaEnviadoNoEnviaOtroCorreo() {
        Notificacion enviada = pendiente(1);
        enviada.setEstado(EstadoNotificacion.ENVIADO);
        when(repositorio.findByEventoId(ID)).thenReturn(Optional.of(enviada));

        servicio.procesar(prestamo());

        verify(mailSender, never()).send(any(SimpleMailMessage.class));
        verify(repositorio, never()).saveAndFlush(any());
        verify(repositorio, never()).save(any());
    }

    @Test
    void eventoYaFallidoTambienSeDescarta() {
        Notificacion fallida = pendiente(3);
        fallida.setEstado(EstadoNotificacion.FALLIDO);
        when(repositorio.findByEventoId(ID)).thenReturn(Optional.of(fallida));

        servicio.procesar(prestamo());

        verify(mailSender, never()).send(any(SimpleMailMessage.class));
    }

    @Test
    void insertConcurrenteDelMismoEventoSeTrataComoDuplicado() {
        when(repositorio.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("uk_not_evento_id"));
        Notificacion otra = pendiente(0);
        when(repositorio.findByEventoId(ID)).thenReturn(Optional.empty(), Optional.of(otra));

        servicio.procesar(prestamo());

        verify(mailSender, never()).send(any(SimpleMailMessage.class));
    }

    @Test
    void smtpFallaEnElPrimerIntentoQuedaPendienteYSeReintenta() {
        doThrow(new MailSendException("SMTP caído")).when(mailSender).send(any(SimpleMailMessage.class));

        assertThatThrownBy(() -> servicio.procesar(prestamo()))
                .isInstanceOf(MailException.class)
                .isNotInstanceOf(AmqpRejectAndDontRequeueException.class);

        Notificacion n = guardada();
        assertThat(n.getIntentos()).isEqualTo(1);
        assertThat(n.getEstado()).isEqualTo(EstadoNotificacion.PENDIENTE);
        assertThat(n.getFechaEnvio()).isNull();
        verify(repositorio).save(n);
    }

    @Test
    void cp17TercerIntentoFallidoQuedaFallidoYVaALaDlq() {
        Notificacion n = pendiente(2);
        when(repositorio.findByEventoId(ID)).thenReturn(Optional.of(n));
        doThrow(new MailSendException("SMTP caído")).when(mailSender).send(any(SimpleMailMessage.class));

        assertThatThrownBy(() -> servicio.procesar(prestamo()))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);

        assertThat(n.getEstado()).isEqualTo(EstadoNotificacion.FALLIDO);
        assertThat(n.getIntentos()).isEqualTo(3);
        assertThat(n.getFechaEnvio()).isNull();
        verify(repositorio).save(n);
        verify(repositorio, never()).saveAndFlush(any());
    }

    @Test
    void pendienteConUnIntentoYAhoraElSmtpFuncionaQuedaEnviado() {
        Notificacion n = pendiente(1);
        when(repositorio.findByEventoId(ID)).thenReturn(Optional.of(n));

        servicio.procesar(prestamo());

        verify(mailSender, times(1)).send(any(SimpleMailMessage.class));
        assertThat(n.getEstado()).isEqualTo(EstadoNotificacion.ENVIADO);
        assertThat(n.getIntentos()).isEqualTo(2);
        assertThat(n.getFechaEnvio()).isNotNull();
    }

    @Test
    void pendienteConIntentosAgotadosPasaAFallidoSinEnviar() {
        Notificacion n = pendiente(3);
        when(repositorio.findByEventoId(ID)).thenReturn(Optional.of(n));

        assertThatThrownBy(() -> servicio.procesar(prestamo()))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);

        verify(mailSender, never()).send(any(SimpleMailMessage.class));
        assertThat(n.getEstado()).isEqualTo(EstadoNotificacion.FALLIDO);
        assertThat(n.getIntentos()).isEqualTo(3);
    }

    @Test
    void reservaGuardaResNumeroYPreCodigoNulo() {
        EventoRecibido reserva = new EventoRecibido(ID, "RESERVA_REGISTRADA", LocalDateTime.now(), 2,
                "ana.rios@gmail.com", "Ana Ríos", 99, "R-000007", "Clean Code", null, null, null,
                LocalDateTime.of(2026, 11, 1, 16, 30), null, null);

        servicio.procesar(reserva);

        Notificacion n = guardada();
        assertThat(n.getPreCodigo()).isNull();
        assertThat(n.getResNumero()).isEqualTo("R-000007");
        assertThat(n.getTipo()).isEqualTo(TipoEvento.RESERVA_REGISTRADA);
    }

    void assertInvalido(EventoRecibido e) {
        assertThatThrownBy(() -> servicio.procesar(e)).isInstanceOf(AmqpRejectAndDontRequeueException.class);
        verify(repositorio, never()).saveAndFlush(any());
        verify(repositorio, never()).save(any());
        verify(mailSender, never()).send(any(SimpleMailMessage.class));
    }

    @Test
    void tipoDesconocidoVaDirectoALaDlq() {
        assertInvalido(new EventoRecibido(ID, "LIBRO_PERDIDO", null, 2, "ana.rios@gmail.com", "Ana", 15,
                null, "Clean Code", null, null, null, null, null, null));
    }

    @Test
    void correoInvalidoVaDirectoALaDlq() {
        assertInvalido(new EventoRecibido(ID, "PRESTAMO_REGISTRADO", null, 2, "ana.rios-gmail.com", "Ana", 15,
                null, "Clean Code", null, null, null, null, null, null));
    }

    @Test
    void reservaSinResNumeroVaDirectoALaDlq() {
        assertInvalido(new EventoRecibido(ID, "RESERVA_VENCIDA", null, 2, "ana.rios@gmail.com", "Ana", null,
                null, "Clean Code", null, null, null, null, null, null));
    }

    @Test
    void sinEventoIdVaDirectoALaDlq() {
        assertInvalido(new EventoRecibido(null, "PRESTAMO_REGISTRADO", null, 2, "ana.rios@gmail.com", "Ana", 15,
                null, "Clean Code", null, null, null, null, null, null));
    }

    @Test
    void prestamoSinPreCodigoOUsuarioInvalidoVanDirectoALaDlq() {
        assertInvalido(new EventoRecibido(ID, "DEVOLUCION_REGISTRADA", null, 2, "ana.rios@gmail.com", "Ana", null,
                null, "Clean Code", null, 0, null, null, null, null));
        assertInvalido(new EventoRecibido(ID, "PRESTAMO_REGISTRADO", null, 0, "ana.rios@gmail.com", "Ana", 15,
                null, "Clean Code", null, null, null, null, null, null));
    }

    // ---------- Fase 3: códigos de cuenta que pide ms-usuarios ----------

    static EventoRecibido codigoVerificacion(String codigo) {
        return new EventoRecibido(ID, "CODIGO_VERIFICACION", LocalDateTime.now(), 9, "lucia.mendoza@unu.edu.pe",
                "Lucía Mendoza Ruiz", null, null, null, null, null, null, null, codigo, 15);
    }

    @Test
    void codigoDeCuentaLlegaEnElCorreoPeroElHistorialLoGuardaOculto() {
        servicio.procesar(codigoVerificacion("482913"));

        org.mockito.ArgumentCaptor<SimpleMailMessage> c = org.mockito.ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(c.capture());
        assertThat(c.getValue().getTo()).containsExactly("lucia.mendoza@unu.edu.pe");
        assertThat(c.getValue().getText()).contains("482913").contains("15 minutos");

        Notificacion n = guardada();
        assertThat(n.getTipo()).isEqualTo(TipoEvento.CODIGO_VERIFICACION);
        assertThat(n.getEstado()).isEqualTo(EstadoNotificacion.ENVIADO);
        assertThat(n.getPreCodigo()).isNull();
        assertThat(n.getResNumero()).isNull();
        assertThat(n.getMensaje()).doesNotContain("482913").contains("******");
    }

    @Test
    void eventoDeCuentaSinCodigoValidoVaDirectoALaDlq() {
        assertInvalido(codigoVerificacion(null));
        assertInvalido(codigoVerificacion("12ab56"));
    }

    @Test
    void codigoDeActivacionTambienSeGuardaOculto() {
        servicio.procesar(new EventoRecibido(ID, "CODIGO_ACTIVACION", LocalDateTime.now(), 12, "marco.quispe@unu.edu.pe",
                "Marco Quispe Lazo", null, null, null, null, null, null, null, "864200", 1440));

        Notificacion n = guardada();
        assertThat(n.getTipo()).isEqualTo(TipoEvento.CODIGO_ACTIVACION);
        assertThat(n.getMensaje()).doesNotContain("864200").contains("******");
    }
}
