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
import pe.edu.unu.biblioteca.prestamos.dto.LectorDto;
import pe.edu.unu.biblioteca.prestamos.dto.PrestamoResponse;
import pe.edu.unu.biblioteca.prestamos.dto.RecojoResponse;
import pe.edu.unu.biblioteca.prestamos.dto.SolicitudResponse;
import pe.edu.unu.biblioteca.prestamos.entity.EstadoPrestamo;
import pe.edu.unu.biblioteca.prestamos.entity.Prestamo;
import pe.edu.unu.biblioteca.prestamos.entity.Sancion;
import pe.edu.unu.biblioteca.prestamos.event.EventoNotificacion;
import pe.edu.unu.biblioteca.prestamos.event.TipoEvento;
import pe.edu.unu.biblioteca.prestamos.exception.AccesoDenegadoException;
import pe.edu.unu.biblioteca.prestamos.exception.RecursoNoEncontradoException;
import pe.edu.unu.biblioteca.prestamos.exception.ReglaNegocioException;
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
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PrestamoServiceTest {

    static final ZoneId LIMA = ZoneId.of("America/Lima");
    static final LocalDate HOY = LocalDate.of(2026, 10, 10);
    static final LocalDateTime AHORA = HOY.atTime(10, 0);
    static final String ISBN = "9786071503147";
    final Clock clock = Clock.fixed(AHORA.atZone(LIMA).toInstant(), LIMA);

    @Mock PrestamoRepository prestamoRepository;
    @Mock SancionRepository sancionRepository;
    @Mock LectorService lectores;
    @Mock LibroGateway libroGateway;
    @Mock ApplicationEventPublisher eventos;

    PrestamoService service;

    final LectorDto alumno = new LectorDto(2, "2021000002", "70000002", "Ana", "Ríos", "ana@gmail.com", "ALUMNO", true);
    final LectorDto docente = new LectorDto(3, "2020000003", "70000003", "Luis", "Paz", "luis@gmail.com", "DOCENTE", true);

    static LibroDto libro(int stockDisponible) {
        return new LibroDto(1, ISBN, "Ingeniería del software", "Pressman", "EST-04-B", 3, stockDisponible, true);
    }

    @BeforeEach
    void setUp() {
        ValidadorLector validador = new ValidadorLector(prestamoRepository, sancionRepository, clock);
        service = new PrestamoService(prestamoRepository, sancionRepository, lectores, libroGateway,
                validador, eventos, clock);
    }

    private void prepararSolicitud(LectorDto lector, LibroDto libro) {
        when(lectores.obtenerPorId(lector.usuCodigo())).thenReturn(lector);
        when(libroGateway.obtenerPorIsbn(libro.isbn())).thenReturn(libro);
    }

    private void guardadoAsignaCodigo(int codigo) {
        when(prestamoRepository.saveAndFlush(any(Prestamo.class))).thenAnswer(inv -> {
            Prestamo p = inv.getArgument(0);
            p.setCodigo(codigo);
            return p;
        });
    }

    private Prestamo solicitud(LocalDateTime fechaSolicitud) {
        Prestamo p = new Prestamo();
        p.setCodigo(50);
        p.setCodigoRecojo("R-000001");
        p.setUsuCodigo(2);
        p.setLibCodigo(1);
        p.setFechaSolicitud(fechaSolicitud);
        p.setFechaLimiteRecojo(fechaSolicitud.plusHours(48));
        p.setEstado(EstadoPrestamo.SOLICITADO);
        return p;
    }

    private Prestamo prestamoActivo(LocalDate vencimiento) {
        Prestamo p = solicitud(vencimiento.minusDays(8).atTime(9, 0));
        p.setUsuCodigoBibliotecario(1);
        p.setFechaPrestamo(vencimiento.minusDays(7).atTime(9, 0));
        p.setFechaVencimiento(vencimiento);
        p.setEstado(EstadoPrestamo.ACTIVO);
        return p;
    }

    // ---------- CU-11 Solicitar (el lector, desde el portal) ----------

    @Test
    void cp18_solicitudValidaApartaUnEjemplarPor48Horas() {
        prepararSolicitud(alumno, libro(3));
        when(prestamoRepository.ultimoNumeroRecojo()).thenReturn(122L);
        guardadoAsignaCodigo(100);

        SolicitudResponse r = service.solicitar(2, ISBN);

        assertThat(r.preCodigo()).isEqualTo(100);
        assertThat(r.codigoRecojo()).isEqualTo("R-000123");
        assertThat(r.estado()).isEqualTo("SOLICITADO");
        assertThat(r.fechaLimiteRecojo()).isEqualTo(AHORA.plusHours(48));
        assertThat(r.ubicacion()).isEqualTo("EST-04-B");
        verify(libroGateway).descontarStock(1);
        ArgumentCaptor<EventoNotificacion> evento = ArgumentCaptor.forClass(EventoNotificacion.class);
        verify(eventos).publishEvent(evento.capture());
        assertThat(evento.getValue().tipo()).isEqualTo(TipoEvento.RESERVA_REGISTRADA);
        assertThat(evento.getValue().resNumero()).isEqualTo("R-000123");
        assertThat(evento.getValue().correo()).isEqualTo("ana@gmail.com");
    }

    @Test
    void laSolicitudNoTieneBibliotecarioNiFechasDePrestamo() {
        prepararSolicitud(alumno, libro(3));
        guardadoAsignaCodigo(100);

        service.solicitar(2, ISBN);

        ArgumentCaptor<Prestamo> guardado = ArgumentCaptor.forClass(Prestamo.class);
        verify(prestamoRepository).saveAndFlush(guardado.capture());
        assertThat(guardado.getValue().getUsuCodigoBibliotecario()).isNull();
        assertThat(guardado.getValue().getFechaPrestamo()).isNull();
        assertThat(guardado.getValue().getFechaVencimiento()).isNull();
    }

    @Test
    void cp03_alumnoConTresEnCursoRN01() {
        prepararSolicitud(alumno, libro(3));
        when(prestamoRepository.countByUsuCodigoAndEstadoIn(2, EstadoPrestamo.EN_CURSO)).thenReturn(3L);

        assertThatThrownBy(() -> service.solicitar(2, ISBN))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessageContaining("máximo de 3 préstamos simultáneos")
                .extracting("codigo").isEqualTo("RN01");
        verify(libroGateway, never()).descontarStock(anyInt());
    }

    @Test
    void rn01_docenteConCincoEnCurso() {
        prepararSolicitud(docente, libro(3));
        when(prestamoRepository.countByUsuCodigoAndEstadoIn(3, EstadoPrestamo.EN_CURSO)).thenReturn(5L);

        assertThatThrownBy(() -> service.solicitar(3, ISBN))
                .hasMessageContaining("máximo de 5")
                .extracting("codigo").isEqualTo("RN01");
    }

    @Test
    void cp19_libroSinStockRN03() {
        prepararSolicitud(alumno, libro(0));

        assertThatThrownBy(() -> service.solicitar(2, ISBN))
                .hasMessage("No hay ejemplares disponibles para solicitar")
                .extracting("codigo").isEqualTo("RN03");
        verify(libroGateway, never()).descontarStock(anyInt());
    }

    @Test
    void libroDadoDeBajaRN03() {
        prepararSolicitud(alumno, new LibroDto(1, ISBN, "X", "Y", "EST-01", 3, 3, false));

        assertThatThrownBy(() -> service.solicitar(2, ISBN)).hasMessageContaining("baja");
    }

    @Test
    void cp05_lectorConPrestamoVencidoRN04() {
        prepararSolicitud(alumno, libro(3));
        when(prestamoRepository.existsByUsuCodigoAndEstadoAndFechaVencimientoBefore(2, EstadoPrestamo.ACTIVO, HOY))
                .thenReturn(true);

        assertThatThrownBy(() -> service.solicitar(2, ISBN))
                .hasMessageContaining("Tiene préstamos vencidos")
                .extracting("codigo").isEqualTo("RN04");
    }

    @Test
    void cp06_lectorConSancionVigenteRN05() {
        prepararSolicitud(alumno, libro(3));
        Sancion s = new Sancion();
        s.setFechaFin(HOY.plusDays(1));
        when(sancionRepository.findFirstByUsuCodigoAndFechaFinAfterOrderByFechaFinDesc(2, HOY))
                .thenReturn(Optional.of(s));

        assertThatThrownBy(() -> service.solicitar(2, ISBN))
                .hasMessageContaining("Sanción vigente hasta 10/10/2026")
                .hasMessageContaining("11/10/2026");
    }

    @Test
    void lectorDesactivadoRN05() {
        LectorDto inactivo = new LectorDto(2, "2021000002", "70000002", "Ana", "Ríos", "ana@gmail.com", "ALUMNO", false);
        prepararSolicitud(inactivo, libro(3));

        assertThatThrownBy(() -> service.solicitar(2, ISBN)).hasMessageContaining("desactivado");
    }

    @Test
    void unBibliotecarioNoPuedeSolicitar() {
        LectorDto biblio = new LectorDto(1, "2010000001", "70000001", "Rosa", "Vela", "rosa@gmail.com", "BIBLIOTECARIO", true);
        prepararSolicitud(biblio, libro(3));

        assertThatThrownBy(() -> service.solicitar(1, ISBN)).extracting("codigo").isEqualTo("LECTOR_INVALIDO");
    }

    @Test
    void cp07_mismoLibroSolicitadoOEnPrestamoRN06() {
        prepararSolicitud(alumno, libro(3));
        when(prestamoRepository.existsByUsuCodigoAndLibCodigoAndEstadoIn(2, 1, EstadoPrestamo.EN_CURSO)).thenReturn(true);

        assertThatThrownBy(() -> service.solicitar(2, ISBN))
                .hasMessage("Ya tiene este libro solicitado o en préstamo")
                .extracting("codigo").isEqualTo("RN06");
    }

    @Test
    void cp12_msLibrosCaidoNoRegistraNada() {   // RNF07
        when(lectores.obtenerPorId(2)).thenReturn(alumno);
        when(libroGateway.obtenerPorIsbn(any())).thenThrow(new ServicioNoDisponibleException("caído"));

        assertThatThrownBy(() -> service.solicitar(2, ISBN)).isInstanceOf(ServicioNoDisponibleException.class);
        verify(prestamoRepository, never()).saveAndFlush(any());
    }

    @Test
    void cp13_otraSolicitudTomoElUltimoEjemplar() {
        prepararSolicitud(alumno, libro(1));
        doThrow(new ReglaNegocioException("RN03", "El libro no tiene ejemplares disponibles"))
                .when(libroGateway).descontarStock(1);

        assertThatThrownBy(() -> service.solicitar(2, ISBN)).extracting("codigo").isEqualTo("RN03");
        verify(prestamoRepository, never()).saveAndFlush(any());
    }

    @Test
    void siFallaElGuardadoSeReponeElStock() {   // compensación
        prepararSolicitud(alumno, libro(3));
        when(prestamoRepository.saveAndFlush(any(Prestamo.class)))
                .thenThrow(new DataIntegrityViolationException("uk_pre_en_curso_lector_libro"));

        assertThatThrownBy(() -> service.solicitar(2, ISBN)).extracting("codigo").isEqualTo("SOLICITUD_DUPLICADA");
        verify(libroGateway).reponerStock(1);
        verify(eventos, never()).publishEvent(any(Object.class));
    }

    @Test
    void siFallaElGuardadoPorOtroErrorTambienSeReponeYSePropaga() {
        prepararSolicitud(alumno, libro(3));
        when(prestamoRepository.saveAndFlush(any(Prestamo.class))).thenThrow(new IllegalStateException("bd"));

        assertThatThrownBy(() -> service.solicitar(2, ISBN)).isInstanceOf(IllegalStateException.class);
        verify(libroGateway).reponerStock(1);
    }

    // ---------- Cancelar (el lector) ----------

    @Test
    void cancelarSolicitudReponeStock() {
        Prestamo s = solicitud(AHORA.minusHours(1));
        when(prestamoRepository.findById(50)).thenReturn(Optional.of(s));

        service.cancelar(50, 2);

        assertThat(s.getEstado()).isEqualTo(EstadoPrestamo.CANCELADO);
        verify(libroGateway).reponerStock(1);
    }

    @Test
    void noSePuedeCancelarUnaSolicitudAjena() {
        when(prestamoRepository.findById(50)).thenReturn(Optional.of(solicitud(AHORA.minusHours(1))));

        assertThatThrownBy(() -> service.cancelar(50, 99)).isInstanceOf(AccesoDenegadoException.class);
        verify(libroGateway, never()).reponerStock(anyInt());
    }

    @Test
    void noSePuedeCancelarUnPrestamoYaEntregado() {
        when(prestamoRepository.findById(50)).thenReturn(Optional.of(prestamoActivo(HOY.plusDays(3))));

        assertThatThrownBy(() -> service.cancelar(50, 2)).extracting("codigo").isEqualTo("SOLICITUD_NO_PENDIENTE");
    }

    // ---------- CU-12 Buscar por código de recojo y entregar (el bibliotecario) ----------

    @Test
    void buscarPorCodigoMuestraDatosDelLector() {
        when(prestamoRepository.findByCodigoRecojo("R-000001")).thenReturn(Optional.of(solicitud(AHORA.minusHours(2))));
        when(lectores.obtenerPorId(2)).thenReturn(alumno);
        when(libroGateway.obtenerPorId(1)).thenReturn(libro(2));

        RecojoResponse d = service.buscarPorCodigoRecojo("R-000001");

        assertThat(d.dni()).isEqualTo("70000002");
        assertThat(d.vigente()).isTrue();
        assertThat(d.tituloLibro()).isEqualTo("Ingeniería del software");
    }

    @Test
    void buscarSolicitudVencidaNoEsVigente() {
        when(prestamoRepository.findByCodigoRecojo("R-000001")).thenReturn(Optional.of(solicitud(AHORA.minusHours(49))));
        when(lectores.obtenerPorId(2)).thenReturn(alumno);
        when(libroGateway.obtenerPorId(1)).thenReturn(libro(2));

        assertThat(service.buscarPorCodigoRecojo("R-000001").vigente()).isFalse();
    }

    @Test
    void buscarCodigoInexistente() {
        when(prestamoRepository.findByCodigoRecojo("R-999999")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.buscarPorCodigoRecojo("R-999999"))
                .isInstanceOf(RecursoNoEncontradoException.class);
    }

    private void prepararEntrega(Prestamo p, LectorDto lector) {
        when(prestamoRepository.findById(50)).thenReturn(Optional.of(p));
        when(lectores.obtenerPorId(2)).thenReturn(lector);
    }

    @Test
    void cp21_entregaConDniActivaElPrestamoSinDescontarStock() {
        Prestamo p = solicitud(AHORA.minusHours(5));
        prepararEntrega(p, alumno);
        when(libroGateway.obtenerPorId(1)).thenReturn(libro(2));

        PrestamoResponse r = service.entregar(50, "70000002", 1);

        assertThat(r.estado()).isEqualTo("ACTIVO");
        assertThat(r.fechaPrestamo()).isEqualTo(AHORA);
        assertThat(r.fechaVencimiento()).isEqualTo(HOY.plusDays(7));   // RN02: el plazo corre desde la entrega
        assertThat(p.getUsuCodigoBibliotecario()).isEqualTo(1);
        verify(libroGateway, never()).descontarStock(anyInt());
        ArgumentCaptor<EventoNotificacion> evento = ArgumentCaptor.forClass(EventoNotificacion.class);
        verify(eventos).publishEvent(evento.capture());
        assertThat(evento.getValue().tipo()).isEqualTo(TipoEvento.PRESTAMO_REGISTRADO);
    }

    @Test
    void entregaADocenteVenceEn14Dias() {
        Prestamo p = solicitud(AHORA.minusHours(5));
        p.setUsuCodigo(2);
        LectorDto doc = new LectorDto(2, "2020000003", "70000003", "Luis", "Paz", "luis@gmail.com", "DOCENTE", true);
        prepararEntrega(p, doc);
        when(libroGateway.obtenerPorId(1)).thenReturn(libro(2));

        assertThat(service.entregar(50, "2020000003", 1).fechaVencimiento()).isEqualTo(HOY.plusDays(14));
    }

    @Test
    void cp20_documentoQueNoCoincideNoEntrega() {
        Prestamo p = solicitud(AHORA.minusHours(5));
        prepararEntrega(p, alumno);

        assertThatThrownBy(() -> service.entregar(50, "12345678", 1))
                .isInstanceOf(ReglaNegocioException.class)
                .extracting("codigo").isEqualTo("RN10");
        assertThat(p.getEstado()).isEqualTo(EstadoPrestamo.SOLICITADO);
        verify(prestamoRepository, never()).saveAndFlush(any());
    }

    @Test
    void entregaFueraDePlazoRN09() {
        when(prestamoRepository.findById(50)).thenReturn(Optional.of(solicitud(AHORA.minusHours(49))));

        assertThatThrownBy(() -> service.entregar(50, "70000002", 1)).extracting("codigo").isEqualTo("RN09");
    }

    @Test
    void entregaDeSolicitudCanceladaRN10() {
        Prestamo p = solicitud(AHORA.minusHours(1));
        p.setEstado(EstadoPrestamo.CANCELADO);
        when(prestamoRepository.findById(50)).thenReturn(Optional.of(p));

        assertThatThrownBy(() -> service.entregar(50, "70000002", 1)).hasMessageContaining("CANCELADO");
    }

    @Test
    void entregaALectorSancionadoSeRechaza() {   // RN05 se vuelve a verificar al entregar
        prepararEntrega(solicitud(AHORA.minusHours(5)), alumno);
        Sancion s = new Sancion();
        s.setFechaFin(HOY.plusDays(2));
        when(sancionRepository.findFirstByUsuCodigoAndFechaFinAfterOrderByFechaFinDesc(2, HOY))
                .thenReturn(Optional.of(s));

        assertThatThrownBy(() -> service.entregar(50, "70000002", 1)).extracting("codigo").isEqualTo("RN05");
    }

    @Test
    void entregaDeSolicitudInexistente() {
        when(prestamoRepository.findById(9)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.entregar(9, "70000002", 1)).isInstanceOf(RecursoNoEncontradoException.class);
    }

    // ---------- CU-07 Registrar devolución ----------

    private void prepararDevolucion(Prestamo p) {
        when(prestamoRepository.findById(50)).thenReturn(Optional.of(p));
        when(lectores.obtenerPorId(2)).thenReturn(alumno);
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
        ArgumentCaptor<EventoNotificacion> publicados = ArgumentCaptor.forClass(EventoNotificacion.class);
        verify(eventos, times(2)).publishEvent(publicados.capture());
        List<TipoEvento> tipos = publicados.getAllValues().stream().map(EventoNotificacion::tipo).toList();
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
                .hasMessageContaining("DEVUELTO")
                .extracting("codigo").isEqualTo("PRESTAMO_NO_ACTIVO");
        verify(libroGateway, never()).reponerStock(anyInt());
    }

    @Test
    void noSePuedeDevolverUnaSolicitudQueNoSeRecogio() {
        when(prestamoRepository.findById(50)).thenReturn(Optional.of(solicitud(AHORA.minusHours(1))));

        assertThatThrownBy(() -> service.registrarDevolucion(50)).extracting("codigo").isEqualTo("PRESTAMO_NO_ACTIVO");
    }

    @Test
    void devolucionDePrestamoInexistente() {
        when(prestamoRepository.findById(999)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.registrarDevolucion(999)).isInstanceOf(RecursoNoEncontradoException.class);
    }

    @Test
    void devolucionConMsLibrosCaidoLanza503() {   // RNF07: @Transactional deshace lo guardado
        prepararDevolucion(prestamoActivo(HOY));
        doThrow(new ServicioNoDisponibleException("caído")).when(libroGateway).reponerStock(1);

        assertThatThrownBy(() -> service.registrarDevolucion(50)).isInstanceOf(ServicioNoDisponibleException.class);
        verify(eventos, never()).publishEvent(any(Object.class));
    }
}
