package pe.edu.unu.biblioteca.prestamos.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import pe.edu.unu.biblioteca.prestamos.client.dto.LibroDto;
import pe.edu.unu.biblioteca.prestamos.dto.LectorDto;
import pe.edu.unu.biblioteca.prestamos.entity.EstadoPrestamo;
import pe.edu.unu.biblioteca.prestamos.entity.Prestamo;
import pe.edu.unu.biblioteca.prestamos.event.EventoNotificacion;
import pe.edu.unu.biblioteca.prestamos.event.TipoEvento;
import pe.edu.unu.biblioteca.prestamos.exception.ServicioNoDisponibleException;
import pe.edu.unu.biblioteca.prestamos.gateway.LibroGateway;
import pe.edu.unu.biblioteca.prestamos.lector.LectorService;
import pe.edu.unu.biblioteca.prestamos.repository.PrestamoRepository;
import pe.edu.unu.biblioteca.prestamos.repository.SancionRepository;

import java.time.*;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TareasServiceTest {

    static final ZoneId LIMA = ZoneId.of("America/Lima");
    static final LocalDateTime AHORA = LocalDateTime.of(2026, 10, 10, 10, 0);
    final Clock clock = Clock.fixed(AHORA.atZone(LIMA).toInstant(), LIMA);

    @Mock PrestamoRepository prestamoRepository;
    @Mock SancionRepository sancionRepository;
    @Mock LectorService lectores;
    @Mock LibroGateway libroGateway;
    @Mock ApplicationEventPublisher eventos;

    TareasService service;

    final LectorDto docente = new LectorDto(3, "2020000003", "70000003", "Luis", "Paz", "luis@gmail.com", "DOCENTE", true);
    final LibroDto libro = new LibroDto(6, "9780321125217", "Domain-Driven Design", "Evans", "EST-03-B", 2, 0, true);

    @BeforeEach
    void setUp() {
        service = new TareasService(prestamoRepository, sancionRepository,
                lectores, libroGateway, eventos, clock);
    }

    private Prestamo solicitud(EstadoPrestamo estado) {
        Prestamo p = new Prestamo();
        p.setCodigo(2);
        p.setCodigoRecojo("R-000002");
        p.setUsuCodigo(3);
        p.setLibCodigo(6);
        p.setFechaSolicitud(AHORA.minusHours(50));
        p.setFechaLimiteRecojo(AHORA.minusHours(2));
        p.setEstado(estado);
        return p;
    }

    private Prestamo prestamo() {
        Prestamo p = new Prestamo();
        p.setCodigo(8);
        p.setUsuCodigo(3);
        p.setLibCodigo(6);
        p.setFechaPrestamo(AHORA.minusDays(13));
        p.setFechaVencimiento(AHORA.toLocalDate().plusDays(1));
        p.setDiasRetraso((short) 0);
        p.setEstado(EstadoPrestamo.ACTIVO);
        return p;
    }

    @Test
    void solicitudesPorVencerDevuelveLosCodigos() {
        when(prestamoRepository.findByEstadoAndFechaLimiteRecojoBefore(EstadoPrestamo.SOLICITADO, AHORA))
                .thenReturn(List.of(solicitud(EstadoPrestamo.SOLICITADO)));

        assertThat(service.solicitudesPorVencer()).containsExactly(2);
    }

    @Test
    void cp22_vencerSolicitudLaMarcaExpiradaReponeStockYPublica() {
        Prestamo s = solicitud(EstadoPrestamo.SOLICITADO);
        when(prestamoRepository.findById(2)).thenReturn(Optional.of(s));
        when(lectores.obtenerPorId(3)).thenReturn(docente);
        when(libroGateway.obtenerPorId(6)).thenReturn(libro);

        service.vencerSolicitud(2);

        assertThat(s.getEstado()).isEqualTo(EstadoPrestamo.EXPIRADO);
        InOrder orden = inOrder(prestamoRepository, libroGateway, eventos);
        orden.verify(prestamoRepository).saveAndFlush(s);
        orden.verify(libroGateway).reponerStock(6);
        ArgumentCaptor<EventoNotificacion> evento = ArgumentCaptor.forClass(EventoNotificacion.class);
        orden.verify(eventos).publishEvent(evento.capture());
        assertThat(evento.getValue().tipo()).isEqualTo(TipoEvento.RESERVA_VENCIDA);
        assertThat(evento.getValue().resNumero()).isEqualTo("R-000002");
        assertThat(evento.getValue().correo()).isEqualTo("luis@gmail.com");
    }

    @Test
    void unaSolicitudYaEntregadaNoSeToca() {
        when(prestamoRepository.findById(2)).thenReturn(Optional.of(solicitud(EstadoPrestamo.ACTIVO)));

        service.vencerSolicitud(2);

        verify(prestamoRepository, never()).saveAndFlush(any());
        verifyNoInteractions(libroGateway, lectores, eventos);
    }

    @Test
    void siMsLibrosFallaAlReponerSeLanzaYNoSePublica() {
        when(prestamoRepository.findById(2)).thenReturn(Optional.of(solicitud(EstadoPrestamo.SOLICITADO)));
        when(lectores.obtenerPorId(3)).thenReturn(docente);
        when(libroGateway.obtenerPorId(6)).thenReturn(libro);
        doThrow(new ServicioNoDisponibleException("caído")).when(libroGateway).reponerStock(6);

        assertThatThrownBy(() -> service.vencerSolicitud(2)).isInstanceOf(ServicioNoDisponibleException.class);

        verifyNoInteractions(eventos);   // el @Transactional deshace el cambio de estado
    }

    @Test
    void prestamosQueVencenMananaBuscaPorLaFechaDeMañana() {
        when(prestamoRepository.findByEstadoAndFechaVencimiento(EstadoPrestamo.ACTIVO, LocalDate.of(2026, 10, 11)))
                .thenReturn(List.of(prestamo()));

        assertThat(service.prestamosQueVencenManana()).containsExactly(8);
    }

    @Test
    void recordarVencimientoPublicaPrestamoPorVencer() {   // RF11
        when(prestamoRepository.findById(8)).thenReturn(Optional.of(prestamo()));
        when(lectores.obtenerPorId(3)).thenReturn(docente);
        when(libroGateway.obtenerPorId(6)).thenReturn(libro);

        service.recordarVencimiento(8);

        ArgumentCaptor<EventoNotificacion> evento = ArgumentCaptor.forClass(EventoNotificacion.class);
        verify(eventos).publishEvent(evento.capture());
        assertThat(evento.getValue().tipo()).isEqualTo(TipoEvento.PRESTAMO_POR_VENCER);
        assertThat(evento.getValue().preCodigo()).isEqualTo(8);
        assertThat(evento.getValue().fechaVencimiento()).isEqualTo(LocalDate.of(2026, 10, 11));
    }

    @Test
    void unPrestamoYaDevueltoNoGeneraRecordatorio() {
        Prestamo p = prestamo();
        p.setEstado(EstadoPrestamo.DEVUELTO);
        when(prestamoRepository.findById(8)).thenReturn(Optional.of(p));

        service.recordarVencimiento(8);

        verifyNoInteractions(eventos, lectores, libroGateway);
    }

    @Test
    void marcarSancionesCumplidasUsaLaFechaDeHoy() {
        when(sancionRepository.marcarCumplidas(LocalDate.of(2026, 10, 10))).thenReturn(2);

        assertThat(service.marcarSancionesCumplidas()).isEqualTo(2);
    }

    @Test
    void losEventosDeLasTareasTienenIdDeterministico() {   // RNF09: una tarea repetida no duplica correos
        Prestamo p = prestamo();
        Prestamo r = solicitud(EstadoPrestamo.EXPIRADO);

        assertThat(EventoNotificacion.prestamoPorVencer(p, docente, "DDD", AHORA).eventoId())
                .isEqualTo(EventoNotificacion.prestamoPorVencer(p, docente, "DDD", AHORA.plusHours(1)).eventoId());
        assertThat(EventoNotificacion.solicitudVencida(r, docente, "DDD", AHORA).eventoId())
                .isEqualTo(EventoNotificacion.solicitudVencida(r, docente, "DDD", AHORA.plusHours(1)).eventoId());
        // los demás eventos siguen con UUID aleatorio
        assertThat(EventoNotificacion.prestamoRegistrado(p, docente, "DDD", AHORA).eventoId())
                .isNotEqualTo(EventoNotificacion.prestamoRegistrado(p, docente, "DDD", AHORA).eventoId());
    }
}
