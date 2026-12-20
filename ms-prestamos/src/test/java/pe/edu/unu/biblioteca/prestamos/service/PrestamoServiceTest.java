package pe.edu.unu.biblioteca.prestamos.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import pe.edu.unu.biblioteca.prestamos.client.dto.LibroDto;
import pe.edu.unu.biblioteca.prestamos.client.dto.UsuarioDto;
import pe.edu.unu.biblioteca.prestamos.dto.PrestamoResponse;
import pe.edu.unu.biblioteca.prestamos.entity.EstadoPrestamo;
import pe.edu.unu.biblioteca.prestamos.entity.EstadoReserva;
import pe.edu.unu.biblioteca.prestamos.entity.Prestamo;
import pe.edu.unu.biblioteca.prestamos.entity.Sancion;
import pe.edu.unu.biblioteca.prestamos.event.EventoNotificacion;
import pe.edu.unu.biblioteca.prestamos.event.TipoEvento;
import pe.edu.unu.biblioteca.prestamos.exception.RecursoNoEncontradoException;
import pe.edu.unu.biblioteca.prestamos.exception.ReglaNegocioException;
import pe.edu.unu.biblioteca.prestamos.exception.ServicioNoDisponibleException;
import pe.edu.unu.biblioteca.prestamos.gateway.LibroGateway;
import pe.edu.unu.biblioteca.prestamos.gateway.UsuarioGateway;
import pe.edu.unu.biblioteca.prestamos.repository.PrestamoRepository;
import pe.edu.unu.biblioteca.prestamos.repository.ReservaRepository;
import pe.edu.unu.biblioteca.prestamos.repository.SancionRepository;

import java.time.*;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PrestamoServiceTest {

    static final ZoneId LIMA = ZoneId.of("America/Lima");
    static final LocalDate HOY = LocalDate.of(2026, 10, 10);
    final Clock clock = Clock.fixed(HOY.atTime(10, 0).atZone(LIMA).toInstant(), LIMA);

    @Mock PrestamoRepository prestamoRepository;
    @Mock SancionRepository sancionRepository;
    @Mock ReservaRepository reservaRepository;
    @Mock UsuarioGateway usuarioGateway;
    @Mock LibroGateway libroGateway;
    @Mock ApplicationEventPublisher eventos;

    PrestamoService service;

    final UsuarioDto alumno = new UsuarioDto(2, "2021000002", "70000002", "Ana", "Ríos", "ana@gmail.com", "ALUMNO", true);
    final UsuarioDto docente = new UsuarioDto(3, "2020000003", "70000003", "Luis", "Paz", "luis@gmail.com", "DOCENTE", true);

    static LibroDto libro(int stockDisponible) {
        return new LibroDto(1, "9786071503147", "Ingeniería del software", "Pressman", "EST-04-B", 3, stockDisponible, true);
    }

    @BeforeEach
    void setUp() {
        ValidadorLector validador = new ValidadorLector(prestamoRepository, sancionRepository, reservaRepository, clock);
        service = new PrestamoService(prestamoRepository, sancionRepository, usuarioGateway, libroGateway,
                validador, eventos, clock);
    }

    private void prepararConsulta(UsuarioDto lector, LibroDto libro) {
        when(usuarioGateway.obtenerPorCodigo(lector.codigoUniversitario())).thenReturn(lector);
        when(libroGateway.obtenerPorIsbn(libro.isbn())).thenReturn(libro);
    }

    private void guardadoAsignaCodigo(int codigo) {
        when(prestamoRepository.saveAndFlush(any(Prestamo.class))).thenAnswer(inv -> {
            Prestamo p = inv.getArgument(0);
            p.setCodigo(codigo);
            return p;
        });
    }

    private Prestamo prestamoActivo(LocalDate vencimiento) {
        Prestamo p = new Prestamo();
        p.setCodigo(50);
        p.setUsuCodigo(2);
        p.setLibCodigo(1);
        p.setUsuCodigoBibliotecario(1);
        p.setFechaPrestamo(vencimiento.minusDays(7).atTime(9, 0));
        p.setFechaVencimiento(vencimiento);
        p.setDiasRetraso((short) 0);
        p.setEstado(EstadoPrestamo.ACTIVO);
        return p;
    }

    // ---------- CU-06 Registrar préstamo ----------

    @Test
    void cp01_prestamoValidoAlumnoVenceEn7Dias() {
        prepararConsulta(alumno, libro(3));
        when(prestamoRepository.countByUsuCodigoAndEstado(2, EstadoPrestamo.ACTIVO)).thenReturn(1L);
        guardadoAsignaCodigo(100);

        PrestamoResponse r = service.registrarPrestamo("2021000002", "9786071503147", 1);

        assertThat(r.preCodigo()).isEqualTo(100);
        assertThat(r.fechaVencimiento()).isEqualTo(HOY.plusDays(7));
        assertThat(r.estado()).isEqualTo("ACTIVO");
        verify(libroGateway).descontarStock(1);
        ArgumentCaptor<EventoNotificacion> evento = ArgumentCaptor.forClass(EventoNotificacion.class);
        verify(eventos).publishEvent(evento.capture());
        assertThat(evento.getValue().tipo()).isEqualTo(TipoEvento.PRESTAMO_REGISTRADO);
        assertThat(evento.getValue().correo()).isEqualTo("ana@gmail.com");
    }

    @Test
    void cp02_prestamoValidoDocenteVenceEn14Dias() {
        prepararConsulta(docente, libro(3));
        guardadoAsignaCodigo(101);

        PrestamoResponse r = service.registrarPrestamo("2020000003", "9786071503147", 1);

        assertThat(r.fechaVencimiento()).isEqualTo(HOY.plusDays(14));
    }

    @Test
    void cp03_alumnoConTresPrestamosActivosRN01() {
        prepararConsulta(alumno, libro(3));
        when(prestamoRepository.countByUsuCodigoAndEstado(2, EstadoPrestamo.ACTIVO)).thenReturn(3L);

        assertThatThrownBy(() -> service.registrarPrestamo("2021000002", "9786071503147", 1))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("El lector alcanzó el máximo de 3 préstamos simultáneos")   // RNF04 / CU-06
                .extracting("codigo").isEqualTo("RN01");
        verify(libroGateway, never()).descontarStock(anyInt());
    }

    @Test
    void rn01_docenteConCincoPrestamosActivos() {
        prepararConsulta(docente, libro(3));
        when(prestamoRepository.countByUsuCodigoAndEstado(3, EstadoPrestamo.ACTIVO)).thenReturn(5L);

        assertThatThrownBy(() -> service.registrarPrestamo("2020000003", "9786071503147", 1))
                .hasMessage("El lector alcanzó el máximo de 5 préstamos simultáneos")
                .extracting("codigo").isEqualTo("RN01");
    }

    @Test
    void rn01_lasReservasPendientesCuentanEnElLimite() {
        prepararConsulta(alumno, libro(3));
        when(prestamoRepository.countByUsuCodigoAndEstado(2, EstadoPrestamo.ACTIVO)).thenReturn(2L);
        when(reservaRepository.countByUsuCodigoAndEstado(2, EstadoReserva.PENDIENTE)).thenReturn(1L);

        assertThatThrownBy(() -> service.registrarPrestamo("2021000002", "9786071503147", 1))
                .extracting("codigo").isEqualTo("RN01");
    }

    @Test
    void cp04_libroSinStockRN03() {
        prepararConsulta(alumno, libro(0));

        assertThatThrownBy(() -> service.registrarPrestamo("2021000002", "9786071503147", 1))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessageContaining("Libro no disponible")   // CP-04
                .extracting("codigo").isEqualTo("RN03");
        verify(libroGateway, never()).descontarStock(anyInt());
    }

    @Test
    void libroDadoDeBajaRN03() {
        LibroDto baja = new LibroDto(1, "9786071503147", "X", "Y", "EST-01", 3, 3, false);
        prepararConsulta(alumno, baja);

        assertThatThrownBy(() -> service.registrarPrestamo("2021000002", "9786071503147", 1))
                .hasMessageContaining("baja");
    }

    @Test
    void cp05_lectorConPrestamoVencidoRN04() {
        prepararConsulta(alumno, libro(3));
        when(prestamoRepository.existsByUsuCodigoAndEstadoAndFechaVencimientoBefore(2, EstadoPrestamo.ACTIVO, HOY))
                .thenReturn(true);

        assertThatThrownBy(() -> service.registrarPrestamo("2021000002", "9786071503147", 1))
                .hasMessageContaining("Tiene préstamos vencidos")   // CP-05
                .extracting("codigo").isEqualTo("RN04");
    }

    @Test
    void cp06_lectorConSancionVigenteRN05() {
        prepararConsulta(alumno, libro(3));
        Sancion s = new Sancion();
        s.setFechaFin(HOY.plusDays(1));
        when(sancionRepository.findFirstByUsuCodigoAndFechaFinAfterOrderByFechaFinDesc(2, HOY))
                .thenReturn(Optional.of(s));

        assertThatThrownBy(() -> service.registrarPrestamo("2021000002", "9786071503147", 1))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessageContaining("Sanción vigente hasta 10/10/2026")
                .hasMessageContaining("11/10/2026");
    }

    @Test
    void lectorDesactivadoRN05() {
        UsuarioDto inactivo = new UsuarioDto(2, "2021000002", "70000002", "Ana", "Ríos", "ana@gmail.com", "ALUMNO", false);
        prepararConsulta(inactivo, libro(3));

        assertThatThrownBy(() -> service.registrarPrestamo("2021000002", "9786071503147", 1))
                .hasMessageContaining("desactivado");
    }

    @Test
    void bibliotecarioNoPuedeRecibirPrestamos() {
        UsuarioDto biblio = new UsuarioDto(1, "2010000001", "70000001", "Rosa", "Vela", "rosa@gmail.com", "BIBLIOTECARIO", true);
        prepararConsulta(biblio, libro(3));

        assertThatThrownBy(() -> service.registrarPrestamo("2010000001", "9786071503147", 1))
                .extracting("codigo").isEqualTo("LECTOR_INVALIDO");
    }

    @Test
    void cp07_prestamoDuplicadoRN06() {
        prepararConsulta(alumno, libro(3));
        when(prestamoRepository.existsByUsuCodigoAndLibCodigoAndEstado(2, 1, EstadoPrestamo.ACTIVO)).thenReturn(true);

        assertThatThrownBy(() -> service.registrarPrestamo("2021000002", "9786071503147", 1))
                .hasMessageContaining("Ya tiene este libro en préstamo");
    }

    @Test
    void cp12_msLibrosCaidoNoRegistraNada() {   // RNF07
        when(usuarioGateway.obtenerPorCodigo("2021000002")).thenReturn(alumno);
        when(libroGateway.obtenerPorIsbn(any())).thenThrow(new ServicioNoDisponibleException("caído"));

        assertThatThrownBy(() -> service.registrarPrestamo("2021000002", "9786071503147", 1))
                .isInstanceOf(ServicioNoDisponibleException.class);
        verify(prestamoRepository, never()).saveAndFlush(any());
    }

    @Test
    void cp13_otroPrestamoTomoElUltimoEjemplar() {
        prepararConsulta(alumno, libro(1));
        doThrow(new ReglaNegocioException("RN03", "El libro no tiene ejemplares disponibles"))
                .when(libroGateway).descontarStock(1);

        assertThatThrownBy(() -> service.registrarPrestamo("2021000002", "9786071503147", 1))
                .extracting("codigo").isEqualTo("RN03");
        verify(prestamoRepository, never()).saveAndFlush(any());
    }

    @Test
    void siFallaElGuardadoSeReponeElStock() {   // compensación
        prepararConsulta(alumno, libro(3));
        when(prestamoRepository.saveAndFlush(any(Prestamo.class)))
                .thenThrow(new DataIntegrityViolationException("uk_pre_activo_lector_libro"));

        assertThatThrownBy(() -> service.registrarPrestamo("2021000002", "9786071503147", 1))
                .extracting("codigo").isEqualTo("RN06");
        verify(libroGateway).descontarStock(1);
        verify(libroGateway).reponerStock(1);
        verify(eventos, never()).publishEvent(any(Object.class));
    }

    // ---------- CU-07 Registrar devolución ----------

    private void prepararDevolucion(Prestamo p) {
        when(prestamoRepository.findById(50)).thenReturn(Optional.of(p));
        when(usuarioGateway.obtenerPorId(2)).thenReturn(alumno);
        when(libroGateway.obtenerPorId(1)).thenReturn(libro(2));
    }

    @Test
    void cp09_devolucionATiempoSinSancion() {
        prepararDevolucion(prestamoActivo(HOY.plusDays(1)));

        PrestamoResponse r = service.registrarDevolucion(50);

        assertThat(r.estado()).isEqualTo("DEVUELTO");
        assertThat(r.diasRetraso()).isZero();
        assertThat(r.habilitadoDesde()).isNull();
        verify(libroGateway).reponerStock(1);
        verify(sancionRepository, never()).saveAndFlush(any());
        verify(eventos, times(1)).publishEvent(any(Object.class));
    }

    @Test
    void cp10_devolucionConTresDiasDeRetrasoGeneraSancion() {
        prepararDevolucion(prestamoActivo(HOY.minusDays(3)));

        PrestamoResponse r = service.registrarDevolucion(50);

        assertThat(r.estado()).isEqualTo("DEVUELTO_CON_RETRASO");
        assertThat(r.diasRetraso()).isEqualTo(3);
        ArgumentCaptor<Sancion> sancion = ArgumentCaptor.forClass(Sancion.class);
        verify(sancionRepository).saveAndFlush(sancion.capture());
        assertThat(sancion.getValue().getFechaInicio()).isEqualTo(HOY);
        assertThat(sancion.getValue().getFechaFin()).isEqualTo(HOY.plusDays(3));
        ArgumentCaptor<EventoNotificacion> eventosPublicados = ArgumentCaptor.forClass(EventoNotificacion.class);
        verify(eventos, times(2)).publishEvent(eventosPublicados.capture());
        List<TipoEvento> tipos = eventosPublicados.getAllValues().stream().map(EventoNotificacion::tipo).toList();
        assertThat(tipos).containsExactly(TipoEvento.DEVOLUCION_REGISTRADA, TipoEvento.SANCION_GENERADA);
    }

    @Test
    void rn07_ejemploDelReglamento() {   // vence 08/10, devuelve 10/10 -> 2 días -> habilitado el 12/10
        prepararDevolucion(prestamoActivo(LocalDate.of(2026, 10, 8)));

        PrestamoResponse r = service.registrarDevolucion(50);

        assertThat(r.diasRetraso()).isEqualTo(2);
        assertThat(r.habilitadoDesde()).isEqualTo(LocalDate.of(2026, 10, 12));
    }

    @Test
    void cp11_devolverUnPrestamoYaDevuelto() {
        Prestamo p = prestamoActivo(HOY);
        p.setEstado(EstadoPrestamo.DEVUELTO);
        when(prestamoRepository.findById(50)).thenReturn(Optional.of(p));

        assertThatThrownBy(() -> service.registrarDevolucion(50))
                .hasMessageContaining("ya fue devuelto")   // CU-07
                .extracting("codigo").isEqualTo("PRESTAMO_YA_DEVUELTO");
        verify(libroGateway, never()).reponerStock(anyInt());
    }

    @Test
    void devolucionDePrestamoInexistente() {
        when(prestamoRepository.findById(999)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.registrarDevolucion(999))
                .isInstanceOf(RecursoNoEncontradoException.class);
    }

    @Test
    void devolucionConMsLibrosCaidoLanza503() {   // RNF07: @Transactional deshace lo guardado
        prepararDevolucion(prestamoActivo(HOY));
        doThrow(new ServicioNoDisponibleException("caído")).when(libroGateway).reponerStock(1);

        assertThatThrownBy(() -> service.registrarDevolucion(50))
                .isInstanceOf(ServicioNoDisponibleException.class);
        verify(eventos, never()).publishEvent(any(Object.class));
    }
}
