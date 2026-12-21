package pe.edu.unu.biblioteca.prestamos.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import pe.edu.unu.biblioteca.prestamos.dto.LectorDto;
import pe.edu.unu.biblioteca.prestamos.dto.PrestamoResponse;
import pe.edu.unu.biblioteca.prestamos.dto.RecojoResponse;
import pe.edu.unu.biblioteca.prestamos.dto.SolicitudResponse;
import pe.edu.unu.biblioteca.prestamos.entity.EstadoPrestamo;
import pe.edu.unu.biblioteca.prestamos.entity.LibroCopia;
import pe.edu.unu.biblioteca.prestamos.entity.Prestamo;
import pe.edu.unu.biblioteca.prestamos.entity.Sancion;
import pe.edu.unu.biblioteca.prestamos.event.EventoEjemplares;
import pe.edu.unu.biblioteca.prestamos.event.EventoNotificacion;
import pe.edu.unu.biblioteca.prestamos.event.TipoEvento;
import pe.edu.unu.biblioteca.prestamos.exception.AccesoDenegadoException;
import pe.edu.unu.biblioteca.prestamos.exception.RecursoNoEncontradoException;
import pe.edu.unu.biblioteca.prestamos.exception.ReglaNegocioException;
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
    @Mock LibroCopiaRepository libroRepository;
    @Mock ApplicationEventPublisher eventos;

    PrestamoService service;

    final LectorDto alumno = new LectorDto(2, "2021000002", "70000002", "Ana", "Ríos", "ana@gmail.com", "ALUMNO", true);
    final LectorDto docente = new LectorDto(3, "2020000003", "70000003", "Luis", "Paz", "luis@gmail.com", "DOCENTE", true);

    // Copia local del libro: 3 ejemplares en total
    static LibroCopia libro(boolean activo) {
        LibroCopia l = new LibroCopia();
        l.setLibCodigo(1);
        l.setIsbn(ISBN);
        l.setTitulo("Ingeniería del software");
        l.setAutor("Pressman");
        l.setUbicacion("EST-04-B");
        l.setStockTotal((short) 3);
        l.setActivo(activo);
        return l;
    }

    @BeforeEach
    void setUp() {
        ValidadorLector validador = new ValidadorLector(prestamoRepository, sancionRepository, clock);
        // La copia local es real (sin red): solo sus repositorios son simulados
        LibroCopiaService libros = new LibroCopiaService(libroRepository, prestamoRepository, eventos, clock);
        service = new PrestamoService(prestamoRepository, sancionRepository, lectores, libros,
                validador, eventos, clock);
    }

    // enUso = ejemplares del libro ya solicitados o prestados (los cuenta ms-prestamos, no ms-libros)
    private void prepararSolicitud(LectorDto lector, LibroCopia libro, long enUso) {
        when(lectores.obtenerPorId(lector.usuCodigo())).thenReturn(lector);
        lenient().when(libroRepository.findByIsbnParaApartar(ISBN)).thenReturn(Optional.of(libro));
        lenient().when(prestamoRepository.countByLibCodigoAndEstadoIn(1, EstadoPrestamo.EN_CURSO)).thenReturn(enUso);
    }

    private List<Object> publicados() {
        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(eventos, atLeast(0)).publishEvent(captor.capture());
        return captor.getAllValues();
    }

    private List<TipoEvento> avisos() {
        return publicados().stream().filter(EventoNotificacion.class::isInstance)
                .map(e -> ((EventoNotificacion) e).tipo()).toList();
    }

    private EventoNotificacion aviso() {
        return publicados().stream().filter(EventoNotificacion.class::isInstance)
                .map(EventoNotificacion.class::cast).findFirst().orElseThrow();
    }

    private EventoEjemplares ejemplares() {
        return publicados().stream().filter(EventoEjemplares.class::isInstance)
                .map(EventoEjemplares.class::cast).findFirst().orElseThrow();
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
        prepararSolicitud(alumno, libro(true), 0);
        when(prestamoRepository.ultimoNumeroRecojo()).thenReturn(122L);
        guardadoAsignaCodigo(100);

        SolicitudResponse r = service.solicitar(2, ISBN);

        assertThat(r.preCodigo()).isEqualTo(100);
        assertThat(r.codigoRecojo()).isEqualTo("R-000123");
        assertThat(r.estado()).isEqualTo("SOLICITADO");
        assertThat(r.fechaLimiteRecojo()).isEqualTo(AHORA.plusHours(48));
        assertThat(r.ubicacion()).isEqualTo("EST-04-B");
        assertThat(aviso().tipo()).isEqualTo(TipoEvento.RESERVA_REGISTRADA);
        assertThat(aviso().resNumero()).isEqualTo("R-000123");
        assertThat(aviso().correo()).isEqualTo("ana@gmail.com");
        // ms-libros recibe el número de ejemplares en uso de ese libro
        assertThat(ejemplares().libCodigo()).isEqualTo(1);
        assertThat(ejemplares().tipo()).isEqualTo(TipoEvento.EJEMPLARES_ACTUALIZADOS);
    }

    @Test
    void laSolicitudNoTieneBibliotecarioNiFechasDePrestamo() {
        prepararSolicitud(alumno, libro(true), 0);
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
        prepararSolicitud(alumno, libro(true), 0);
        when(prestamoRepository.countByUsuCodigoAndEstadoIn(2, EstadoPrestamo.EN_CURSO)).thenReturn(3L);

        assertThatThrownBy(() -> service.solicitar(2, ISBN))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessageContaining("máximo de 3 préstamos simultáneos")
                .extracting("codigo").isEqualTo("RN01");
        verify(libroRepository, never()).findByIsbnParaApartar(any());
    }

    @Test
    void rn01_docenteConCincoEnCurso() {
        prepararSolicitud(docente, libro(true), 0);
        when(prestamoRepository.countByUsuCodigoAndEstadoIn(3, EstadoPrestamo.EN_CURSO)).thenReturn(5L);

        assertThatThrownBy(() -> service.solicitar(3, ISBN))
                .hasMessageContaining("máximo de 5")
                .extracting("codigo").isEqualTo("RN01");
    }

    @Test
    void cp19_losTresEjemplaresEnUsoRN03() {
        prepararSolicitud(alumno, libro(true), 3);

        assertThatThrownBy(() -> service.solicitar(2, ISBN))
                .hasMessage("No hay ejemplares disponibles para solicitar")
                .extracting("codigo").isEqualTo("RN03");
        verify(prestamoRepository, never()).saveAndFlush(any());
    }

    @Test
    void conDosEnUsoTodaviaQuedaUno() {
        prepararSolicitud(alumno, libro(true), 2);
        guardadoAsignaCodigo(100);

        assertThat(service.solicitar(2, ISBN).estado()).isEqualTo("SOLICITADO");
    }

    @Test
    void siMsLibrosBajoElTotalPorDebajoDeLoPrestadoNoHayDisponibles() {   // disponibles nunca es negativo
        LibroCopia l = libro(true);
        l.setStockTotal((short) 1);
        prepararSolicitud(alumno, l, 2);

        assertThatThrownBy(() -> service.solicitar(2, ISBN)).extracting("codigo").isEqualTo("RN03");
    }

    @Test
    void isbnQueNoEstaEnLaCopiaLocal() {
        when(lectores.obtenerPorId(2)).thenReturn(alumno);
        when(libroRepository.findByIsbnParaApartar(ISBN)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.solicitar(2, ISBN)).isInstanceOf(RecursoNoEncontradoException.class);
    }

    @Test
    void libroDadoDeBajaRN03() {
        prepararSolicitud(alumno, libro(false), 0);

        assertThatThrownBy(() -> service.solicitar(2, ISBN)).hasMessageContaining("baja");
    }

    @Test
    void cp05_lectorConPrestamoVencidoRN04() {
        prepararSolicitud(alumno, libro(true), 0);
        when(prestamoRepository.existsByUsuCodigoAndEstadoAndFechaVencimientoBefore(2, EstadoPrestamo.ACTIVO, HOY))
                .thenReturn(true);

        assertThatThrownBy(() -> service.solicitar(2, ISBN))
                .hasMessageContaining("Tiene préstamos vencidos")
                .extracting("codigo").isEqualTo("RN04");
    }

    @Test
    void cp06_lectorConSancionVigenteRN05() {
        prepararSolicitud(alumno, libro(true), 0);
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
        prepararSolicitud(inactivo, libro(true), 0);

        assertThatThrownBy(() -> service.solicitar(2, ISBN)).hasMessageContaining("desactivado");
    }

    @Test
    void unBibliotecarioNoPuedeSolicitar() {
        LectorDto biblio = new LectorDto(1, "2010000001", "70000001", "Rosa", "Vela", "rosa@gmail.com", "BIBLIOTECARIO", true);
        prepararSolicitud(biblio, libro(true), 0);

        assertThatThrownBy(() -> service.solicitar(1, ISBN)).extracting("codigo").isEqualTo("LECTOR_INVALIDO");
    }

    @Test
    void cp07_mismoLibroSolicitadoOEnPrestamoRN06() {
        prepararSolicitud(alumno, libro(true), 0);
        when(prestamoRepository.existsByUsuCodigoAndLibCodigoAndEstadoIn(2, 1, EstadoPrestamo.EN_CURSO)).thenReturn(true);

        assertThatThrownBy(() -> service.solicitar(2, ISBN))
                .hasMessage("Ya tiene este libro solicitado o en préstamo")
                .extracting("codigo").isEqualTo("RN06");
    }

    @Test
    void cp12_conMsLibrosApagadoIgualSePuedeSolicitar() {   // fase 5: no hay llamada HTTP a ms-libros
        prepararSolicitud(alumno, libro(true), 1);
        guardadoAsignaCodigo(100);

        assertThat(service.solicitar(2, ISBN).codigoRecojo()).isEqualTo("R-000001");
    }

    @Test
    void siFallaElGuardadoNoSeAvisaNada() {   // @Transactional deshace todo: ya no hay stock remoto que compensar
        prepararSolicitud(alumno, libro(true), 0);
        when(prestamoRepository.saveAndFlush(any(Prestamo.class))).thenThrow(new IllegalStateException("bd"));

        assertThatThrownBy(() -> service.solicitar(2, ISBN)).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(eventos);
    }

    // ---------- Cancelar (el lector) ----------

    @Test
    void cancelarSolicitudReponeStock() {
        Prestamo s = solicitud(AHORA.minusHours(1));
        when(prestamoRepository.findById(50)).thenReturn(Optional.of(s));

        service.cancelar(50, 2);

        assertThat(s.getEstado()).isEqualTo(EstadoPrestamo.CANCELADO);
        assertThat(ejemplares().libCodigo()).isEqualTo(1);   // ms-libros se entera de que quedó un ejemplar libre
    }

    @Test
    void noSePuedeCancelarUnaSolicitudAjena() {
        when(prestamoRepository.findById(50)).thenReturn(Optional.of(solicitud(AHORA.minusHours(1))));

        assertThatThrownBy(() -> service.cancelar(50, 99)).isInstanceOf(AccesoDenegadoException.class);
        verifyNoInteractions(eventos);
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
        when(libroRepository.findById(1)).thenReturn(Optional.of(libro(true)));

        RecojoResponse d = service.buscarPorCodigoRecojo("R-000001");

        assertThat(d.dni()).isEqualTo("70000002");
        assertThat(d.vigente()).isTrue();
        assertThat(d.tituloLibro()).isEqualTo("Ingeniería del software");
    }

    @Test
    void buscarSolicitudVencidaNoEsVigente() {
        when(prestamoRepository.findByCodigoRecojo("R-000001")).thenReturn(Optional.of(solicitud(AHORA.minusHours(49))));
        when(lectores.obtenerPorId(2)).thenReturn(alumno);
        when(libroRepository.findById(1)).thenReturn(Optional.of(libro(true)));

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
        when(libroRepository.findById(1)).thenReturn(Optional.of(libro(true)));

        PrestamoResponse r = service.entregar(50, "70000002", 1);

        assertThat(r.estado()).isEqualTo("ACTIVO");
        assertThat(r.fechaPrestamo()).isEqualTo(AHORA);
        assertThat(r.fechaVencimiento()).isEqualTo(HOY.plusDays(7));   // RN02: el plazo corre desde la entrega
        assertThat(p.getUsuCodigoBibliotecario()).isEqualTo(1);
        // Entregar no cambia cuántos ejemplares están en uso: el ejemplar ya estaba apartado
        assertThat(avisos()).containsExactly(TipoEvento.PRESTAMO_REGISTRADO);
        assertThat(publicados()).noneMatch(EventoEjemplares.class::isInstance);
    }

    @Test
    void entregaADocenteVenceEn14Dias() {
        Prestamo p = solicitud(AHORA.minusHours(5));
        p.setUsuCodigo(2);
        LectorDto doc = new LectorDto(2, "2020000003", "70000003", "Luis", "Paz", "luis@gmail.com", "DOCENTE", true);
        prepararEntrega(p, doc);
        when(libroRepository.findById(1)).thenReturn(Optional.of(libro(true)));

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
        when(libroRepository.findById(1)).thenReturn(Optional.of(libro(true)));
    }

    @Test
    void cp09_devolucionATiempoSinSancion() {
        prepararDevolucion(prestamoActivo(HOY.plusDays(1)));

        PrestamoResponse r = service.registrarDevolucion(50);

        assertThat(r.estado()).isEqualTo("DEVUELTO");
        assertThat(r.diasRetraso()).isZero();
        assertThat(r.habilitadoDesde()).isNull();
        verify(sancionRepository, never()).saveAndFlush(any());
        assertThat(avisos()).containsExactly(TipoEvento.DEVOLUCION_REGISTRADA);
        assertThat(ejemplares().libCodigo()).isEqualTo(1);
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
        assertThat(avisos()).containsExactly(TipoEvento.DEVOLUCION_REGISTRADA, TipoEvento.SANCION_GENERADA);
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
        verifyNoInteractions(eventos);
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
}
