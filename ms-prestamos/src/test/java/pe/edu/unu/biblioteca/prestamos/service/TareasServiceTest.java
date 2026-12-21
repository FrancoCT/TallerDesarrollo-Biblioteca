package pe.edu.unu.biblioteca.prestamos.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import pe.edu.unu.biblioteca.prestamos.dto.LectorDto;
import pe.edu.unu.biblioteca.prestamos.entity.EstadoPrestamo;
import pe.edu.unu.biblioteca.prestamos.entity.LibroCopia;
import pe.edu.unu.biblioteca.prestamos.entity.Prestamo;
import pe.edu.unu.biblioteca.prestamos.event.EventoEjemplares;
import pe.edu.unu.biblioteca.prestamos.event.EventoNotificacion;
import pe.edu.unu.biblioteca.prestamos.event.TipoEvento;
import pe.edu.unu.biblioteca.prestamos.lector.LectorService;
import pe.edu.unu.biblioteca.prestamos.libro.LibroCopiaService;
import pe.edu.unu.biblioteca.prestamos.repository.LibroCopiaRepository;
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
    @Mock LibroCopiaRepository libroRepository;
    @Mock ApplicationEventPublisher eventos;

    TareasService service;

    final LectorDto docente = new LectorDto(3, "2020000003", "70000003", "Luis", "Paz", "luis@gmail.com", "DOCENTE", true);
    final LibroCopia libro = libroCopia(6, "Domain-Driven Design");

    static LibroCopia libroCopia(int codigo, String titulo) {
        LibroCopia l = new LibroCopia();
        l.setLibCodigo(codigo);
        l.setTitulo(titulo);
        l.setStockTotal((short) 2);
        l.setActivo(true);
        return l;
    }

    @BeforeEach
    void setUp() {
        service = new TareasService(prestamoRepository, sancionRepository,
                lectores, new LibroCopiaService(libroRepository, prestamoRepository, eventos, clock), eventos, clock);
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
        when(libroRepository.findById(6)).thenReturn(Optional.of(libro));
        when(prestamoRepository.countByLibCodigoAndEstadoIn(6, EstadoPrestamo.EN_CURSO)).thenReturn(1L);

        service.vencerSolicitud(2);

        assertThat(s.getEstado()).isEqualTo(EstadoPrestamo.EXPIRADO);
        InOrder orden = inOrder(prestamoRepository, eventos);
        orden.verify(prestamoRepository).saveAndFlush(s);
        ArgumentCaptor<Object> publicados = ArgumentCaptor.forClass(Object.class);
        orden.verify(eventos, times(2)).publishEvent(publicados.capture());
        // 1) a ms-libros: queda 1 ejemplar en uso (el otro se liberó)  2) al lector: su solicitud venció
        EventoEjemplares ejemplares = (EventoEjemplares) publicados.getAllValues().get(0);
        assertThat(ejemplares.libCodigo()).isEqualTo(6);
        assertThat(ejemplares.enUso()).isEqualTo(1);
        EventoNotificacion evento = (EventoNotificacion) publicados.getAllValues().get(1);
        assertThat(evento.tipo()).isEqualTo(TipoEvento.RESERVA_VENCIDA);
        assertThat(evento.resNumero()).isEqualTo("R-000002");
        assertThat(evento.correo()).isEqualTo("luis@gmail.com");
    }

    @Test
    void unaSolicitudYaEntregadaNoSeToca() {
        when(prestamoRepository.findById(2)).thenReturn(Optional.of(solicitud(EstadoPrestamo.ACTIVO)));

        service.vencerSolicitud(2);

        verify(prestamoRepository, never()).saveAndFlush(any());
        verifyNoInteractions(libroRepository, lectores, eventos);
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
        when(libroRepository.findById(6)).thenReturn(Optional.of(libro));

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

        verifyNoInteractions(eventos, lectores, libroRepository);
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
