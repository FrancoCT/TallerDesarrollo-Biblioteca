package pe.edu.unu.biblioteca.prestamos.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import pe.edu.unu.biblioteca.prestamos.client.dto.LibroDto;
import pe.edu.unu.biblioteca.prestamos.client.dto.UsuarioDto;
import pe.edu.unu.biblioteca.prestamos.dto.PrestamoResponse;
import pe.edu.unu.biblioteca.prestamos.dto.ReservaDetalleResponse;
import pe.edu.unu.biblioteca.prestamos.dto.ReservaResponse;
import pe.edu.unu.biblioteca.prestamos.entity.EstadoPrestamo;
import pe.edu.unu.biblioteca.prestamos.entity.EstadoReserva;
import pe.edu.unu.biblioteca.prestamos.entity.Prestamo;
import pe.edu.unu.biblioteca.prestamos.entity.Reserva;
import pe.edu.unu.biblioteca.prestamos.event.EventoNotificacion;
import pe.edu.unu.biblioteca.prestamos.event.TipoEvento;
import pe.edu.unu.biblioteca.prestamos.exception.AccesoDenegadoException;
import pe.edu.unu.biblioteca.prestamos.exception.RecursoNoEncontradoException;
import pe.edu.unu.biblioteca.prestamos.exception.ReglaNegocioException;
import pe.edu.unu.biblioteca.prestamos.gateway.LibroGateway;
import pe.edu.unu.biblioteca.prestamos.gateway.UsuarioGateway;
import pe.edu.unu.biblioteca.prestamos.repository.PrestamoRepository;
import pe.edu.unu.biblioteca.prestamos.repository.ReservaRepository;
import pe.edu.unu.biblioteca.prestamos.repository.SancionRepository;

import java.time.*;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReservaServiceTest {

    static final ZoneId LIMA = ZoneId.of("America/Lima");
    static final LocalDateTime AHORA = LocalDateTime.of(2026, 10, 10, 10, 0);
    final Clock clock = Clock.fixed(AHORA.atZone(LIMA).toInstant(), LIMA);

    @Mock ReservaRepository reservaRepository;
    @Mock PrestamoRepository prestamoRepository;
    @Mock SancionRepository sancionRepository;
    @Mock UsuarioGateway usuarioGateway;
    @Mock LibroGateway libroGateway;
    @Mock ApplicationEventPublisher eventos;

    ReservaService service;

    final UsuarioDto alumno = new UsuarioDto(2, "2021000002", "70000002", "Ana", "Ríos", "ana@gmail.com", "ALUMNO", true);
    final LibroDto libro = new LibroDto(6, "9780132350884", "Clean Code", "Martin", "EST-02-A", 3, 2, true);

    @BeforeEach
    void setUp() {
        ValidadorLector validador = new ValidadorLector(prestamoRepository, sancionRepository, reservaRepository, clock);
        service = new ReservaService(reservaRepository, prestamoRepository, usuarioGateway, libroGateway,
                validador, eventos, clock);
    }

    private Reserva reservaPendiente(LocalDateTime fechaReserva) {
        Reserva r = new Reserva();
        r.setCodigo(1);
        r.setNumero("R-000001");
        r.setUsuCodigo(2);
        r.setLibCodigo(6);
        r.setFechaReserva(fechaReserva);
        r.setFechaLimite(fechaReserva.plusHours(48));
        r.setEstado(EstadoReserva.PENDIENTE);
        return r;
    }

    // ---------- CU-11 Reservar ----------

    @Test
    void cp18_reservaValidaQuedaPendiente48Horas() {
        when(usuarioGateway.obtenerPorId(2)).thenReturn(alumno);
        when(libroGateway.obtenerPorIsbn("9780132350884")).thenReturn(libro);
        when(reservaRepository.maxCodigo()).thenReturn(122);
        when(reservaRepository.saveAndFlush(any(Reserva.class))).thenAnswer(inv -> {
            Reserva r = inv.getArgument(0);
            r.setCodigo(123);
            return r;
        });

        ReservaResponse r = service.reservar(2, "9780132350884");

        assertThat(r.numero()).isEqualTo("R-000123");
        assertThat(r.estado()).isEqualTo("PENDIENTE");
        assertThat(r.fechaLimite()).isEqualTo(AHORA.plusHours(48));
        verify(libroGateway).descontarStock(6);
        ArgumentCaptor<EventoNotificacion> evento = ArgumentCaptor.forClass(EventoNotificacion.class);
        verify(eventos).publishEvent(evento.capture());
        assertThat(evento.getValue().tipo()).isEqualTo(TipoEvento.RESERVA_REGISTRADA);
        assertThat(evento.getValue().resNumero()).isEqualTo("R-000123");
    }

    @Test
    void cp19_reservaSinStock() {
        when(usuarioGateway.obtenerPorId(2)).thenReturn(alumno);
        when(libroGateway.obtenerPorIsbn(any())).thenReturn(
                new LibroDto(6, "9780132350884", "Clean Code", "Martin", "EST-02-A", 3, 0, true));

        assertThatThrownBy(() -> service.reservar(2, "9780132350884"))
                .hasMessageContaining("No hay ejemplares disponibles para reservar");
        verify(libroGateway, never()).descontarStock(anyInt());
    }

    @Test
    void cp19_otraOperacionTomoElUltimoEjemplarAlReservar() {
        when(usuarioGateway.obtenerPorId(2)).thenReturn(alumno);
        when(libroGateway.obtenerPorIsbn(any())).thenReturn(
                new LibroDto(6, "9780132350884", "Clean Code", "Martin", "EST-02-A", 3, 1, true));
        doThrow(new ReglaNegocioException("RN03", "Libro no disponible: otra operación tomó el último ejemplar"))
                .when(libroGateway).descontarStock(6);

        assertThatThrownBy(() -> service.reservar(2, "9780132350884"))
                .hasMessage("No hay ejemplares disponibles para reservar")
                .extracting("codigo").isEqualTo("RN03");
        verify(reservaRepository, never()).saveAndFlush(any());
    }

    @Test
    void rn06_noPuedeReservarUnLibroQueYaTieneEnPrestamo() {
        when(usuarioGateway.obtenerPorId(2)).thenReturn(alumno);
        when(libroGateway.obtenerPorIsbn(any())).thenReturn(libro);
        when(prestamoRepository.existsByUsuCodigoAndLibCodigoAndEstado(2, 6, EstadoPrestamo.ACTIVO)).thenReturn(true);

        assertThatThrownBy(() -> service.reservar(2, "9780132350884"))
                .extracting("codigo").isEqualTo("RN06");
    }

    @Test
    void rn06_noPuedeTenerDosReservasPendientesDelMismoLibro() {
        when(usuarioGateway.obtenerPorId(2)).thenReturn(alumno);
        when(libroGateway.obtenerPorIsbn(any())).thenReturn(libro);
        when(reservaRepository.existsByUsuCodigoAndLibCodigoAndEstado(2, 6, EstadoReserva.PENDIENTE)).thenReturn(true);

        assertThatThrownBy(() -> service.reservar(2, "9780132350884"))
                .hasMessageContaining("reserva pendiente");
    }

    @Test
    void siFallaElGuardadoDeLaReservaSeReponeElStock() {
        when(usuarioGateway.obtenerPorId(2)).thenReturn(alumno);
        when(libroGateway.obtenerPorIsbn(any())).thenReturn(libro);
        when(reservaRepository.maxCodigo()).thenReturn(0);
        when(reservaRepository.saveAndFlush(any(Reserva.class)))
                .thenThrow(new org.springframework.dao.DataIntegrityViolationException("uk_res_numero"));

        assertThatThrownBy(() -> service.reservar(2, "9780132350884"))
                .extracting("codigo").isEqualTo("RESERVA_DUPLICADA");
        verify(libroGateway).reponerStock(6);
    }

    // ---------- Cancelar ----------

    @Test
    void cancelarReservaPendienteReponeStock() {
        Reserva r = reservaPendiente(AHORA.minusHours(1));
        when(reservaRepository.findById(1)).thenReturn(Optional.of(r));

        service.cancelar(1, 2);

        assertThat(r.getEstado()).isEqualTo(EstadoReserva.CANCELADA);
        verify(libroGateway).reponerStock(6);
    }

    @Test
    void noSePuedeCancelarUnaReservaAjena() {
        when(reservaRepository.findById(1)).thenReturn(Optional.of(reservaPendiente(AHORA.minusHours(1))));

        assertThatThrownBy(() -> service.cancelar(1, 99))
                .isInstanceOf(AccesoDenegadoException.class);
        verify(libroGateway, never()).reponerStock(anyInt());
    }

    @Test
    void noSePuedeCancelarUnaReservaEntregada() {
        Reserva r = reservaPendiente(AHORA.minusHours(1));
        r.setEstado(EstadoReserva.ENTREGADA);
        when(reservaRepository.findById(1)).thenReturn(Optional.of(r));

        assertThatThrownBy(() -> service.cancelar(1, 2))
                .extracting("codigo").isEqualTo("RESERVA_NO_PENDIENTE");
    }

    // ---------- CU-12 Buscar y entregar ----------

    @Test
    void buscarReservaMuestraDatosDelLector() {
        when(reservaRepository.findByNumero("R-000001")).thenReturn(Optional.of(reservaPendiente(AHORA.minusHours(2))));
        when(usuarioGateway.obtenerPorId(2)).thenReturn(alumno);
        when(libroGateway.obtenerPorId(6)).thenReturn(libro);

        ReservaDetalleResponse d = service.buscarPorNumero("R-000001");

        assertThat(d.dni()).isEqualTo("70000002");
        assertThat(d.vigente()).isTrue();
        assertThat(d.tituloLibro()).isEqualTo("Clean Code");
    }

    @Test
    void buscarReservaInexistente() {
        when(reservaRepository.findByNumero("R-999999")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.buscarPorNumero("R-999999"))
                .isInstanceOf(RecursoNoEncontradoException.class);
    }

    @Test
    void cp21_entregaConDniCorrectoCreaPrestamoSinDescontarStock() {
        Reserva r = reservaPendiente(AHORA.minusHours(5));
        when(reservaRepository.findById(1)).thenReturn(Optional.of(r));
        when(usuarioGateway.obtenerPorId(2)).thenReturn(alumno);
        when(libroGateway.obtenerPorId(6)).thenReturn(libro);
        when(prestamoRepository.saveAndFlush(any(Prestamo.class))).thenAnswer(inv -> {
            Prestamo p = inv.getArgument(0);
            p.setCodigo(200);
            return p;
        });

        PrestamoResponse p = service.registrarEntrega(1, "70000002", 1);

        assertThat(p.preCodigo()).isEqualTo(200);
        assertThat(p.fechaVencimiento()).isEqualTo(AHORA.toLocalDate().plusDays(7));
        assertThat(r.getEstado()).isEqualTo(EstadoReserva.ENTREGADA);
        assertThat(r.getPrestamo().getCodigo()).isEqualTo(200);
        assertThat(r.getUsuCodigoBibliotecario()).isEqualTo(1);
        verify(libroGateway, never()).descontarStock(anyInt());
        verify(eventos).publishEvent(any(Object.class));
    }

    @Test
    void entregaConCodigoUniversitarioTambienEsValida() {
        when(reservaRepository.findById(1)).thenReturn(Optional.of(reservaPendiente(AHORA.minusHours(5))));
        when(usuarioGateway.obtenerPorId(2)).thenReturn(alumno);
        when(libroGateway.obtenerPorId(6)).thenReturn(libro);
        when(prestamoRepository.saveAndFlush(any(Prestamo.class))).thenAnswer(inv -> inv.getArgument(0));

        service.registrarEntrega(1, "2021000002", 1);

        verify(reservaRepository).saveAndFlush(any(Reserva.class));
    }

    @Test
    void cp20_documentoQueNoCoincideNoEntrega() {
        Reserva r = reservaPendiente(AHORA.minusHours(5));
        when(reservaRepository.findById(1)).thenReturn(Optional.of(r));
        when(usuarioGateway.obtenerPorId(2)).thenReturn(alumno);

        assertThatThrownBy(() -> service.registrarEntrega(1, "12345678", 1))
                .isInstanceOf(ReglaNegocioException.class)
                .extracting("codigo").isEqualTo("RN10");
        assertThat(r.getEstado()).isEqualTo(EstadoReserva.PENDIENTE);
        verify(prestamoRepository, never()).saveAndFlush(any());
    }

    @Test
    void entregaFueraDePlazoRN09() {
        when(reservaRepository.findById(1)).thenReturn(Optional.of(reservaPendiente(AHORA.minusHours(49))));

        assertThatThrownBy(() -> service.registrarEntrega(1, "70000002", 1))
                .extracting("codigo").isEqualTo("RN09");
    }

    @Test
    void entregaDeReservaCanceladaRN10() {
        Reserva r = reservaPendiente(AHORA.minusHours(1));
        r.setEstado(EstadoReserva.CANCELADA);
        when(reservaRepository.findById(1)).thenReturn(Optional.of(r));

        assertThatThrownBy(() -> service.registrarEntrega(1, "70000002", 1))
                .hasMessageContaining("CANCELADA");
    }

    @Test
    void entregaDeReservaInexistente() {
        when(reservaRepository.findById(9)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.registrarEntrega(9, "70000002", 1))
                .isInstanceOf(RecursoNoEncontradoException.class);
    }
}
