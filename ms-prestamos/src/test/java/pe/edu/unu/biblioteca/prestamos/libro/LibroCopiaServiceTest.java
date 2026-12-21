package pe.edu.unu.biblioteca.prestamos.libro;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import pe.edu.unu.biblioteca.prestamos.entity.EstadoPrestamo;
import pe.edu.unu.biblioteca.prestamos.entity.LibroCopia;
import pe.edu.unu.biblioteca.prestamos.event.EventoEjemplares;
import pe.edu.unu.biblioteca.prestamos.exception.RecursoNoEncontradoException;
import pe.edu.unu.biblioteca.prestamos.repository.LibroCopiaRepository;
import pe.edu.unu.biblioteca.prestamos.repository.PrestamoRepository;

import java.time.*;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LibroCopiaServiceTest {

    static final ZoneId LIMA = ZoneId.of("America/Lima");
    static final LocalDateTime AHORA = LocalDateTime.of(2026, 12, 20, 10, 0);
    final Clock clock = Clock.fixed(AHORA.atZone(LIMA).toInstant(), LIMA);

    @Mock LibroCopiaRepository repositorio;
    @Mock PrestamoRepository prestamos;
    @Mock ApplicationEventPublisher eventos;

    LibroCopiaService service;

    @BeforeEach
    void setUp() {
        service = new LibroCopiaService(repositorio, prestamos, eventos, clock);
    }

    private LibroCopia copia(LocalDateTime actualizado) {
        LibroCopia l = new LibroCopia();
        l.setLibCodigo(4);
        l.setIsbn("9780134685991");
        l.setTitulo("Effective Java");
        l.setAutor("Joshua Bloch");
        l.setStockTotal((short) 3);
        l.setActivo(true);
        l.setActualizado(actualizado);
        return l;
    }

    private LibroEventoRecibido evento(LocalDateTime fecha, int total, boolean activo) {
        return new LibroEventoRecibido("e1", "LIBRO_ACTUALIZADO", fecha, 4, "9780134685991",
                "Effective Java (3.ª ed.)", "Joshua Bloch", "EST-09-Z", total, activo);
    }

    @Test
    void unLibroNuevoCreaLaCopia() {
        when(repositorio.findById(4)).thenReturn(Optional.empty());

        service.aplicar(evento(AHORA, 5, true));

        ArgumentCaptor<LibroCopia> c = ArgumentCaptor.forClass(LibroCopia.class);
        verify(repositorio).save(c.capture());
        assertThat(c.getValue().getLibCodigo()).isEqualTo(4);
        assertThat(c.getValue().getStockTotal()).isEqualTo((short) 5);
        assertThat(c.getValue().getUbicacion()).isEqualTo("EST-09-Z");
    }

    @Test
    void unEventoMasNuevoReemplazaLaCopia() {
        LibroCopia l = copia(AHORA.minusHours(1));
        when(repositorio.findById(4)).thenReturn(Optional.of(l));

        service.aplicar(evento(AHORA, 1, false));

        assertThat(l.getActivo()).isFalse();
        assertThat(l.getStockTotal()).isEqualTo((short) 1);
        assertThat(l.getTitulo()).isEqualTo("Effective Java (3.ª ed.)");
        verify(repositorio).save(l);
    }

    @Test
    void unEventoViejoQueLlegaTardeSeIgnora() {
        LibroCopia l = copia(AHORA);
        when(repositorio.findById(4)).thenReturn(Optional.of(l));

        service.aplicar(evento(AHORA.minusMinutes(5), 1, false));

        assertThat(l.getActivo()).isTrue();
        verify(repositorio, never()).save(any());
    }

    @Test
    void disponiblesEsElTotalMenosLosEnUsoYNuncaNegativo() {
        LibroCopia l = copia(AHORA);
        when(prestamos.countByLibCodigoAndEstadoIn(4, EstadoPrestamo.EN_CURSO)).thenReturn(1L, 5L);

        assertThat(service.disponibles(l)).isEqualTo(2);
        assertThat(service.disponibles(l)).isZero();
    }

    @Test
    void avisarCambioPublicaElNumeroAbsolutoDeEjemplaresEnUso() {
        when(prestamos.countByLibCodigoAndEstadoIn(4, EstadoPrestamo.EN_CURSO)).thenReturn(2L);

        service.avisarCambio(4);

        ArgumentCaptor<EventoEjemplares> c = ArgumentCaptor.forClass(EventoEjemplares.class);
        verify(eventos).publishEvent(c.capture());
        assertThat(c.getValue().enUso()).isEqualTo(2);
        assertThat(c.getValue().fecha()).isEqualTo(AHORA);
        assertThat(c.getValue().eventoId()).isNotBlank();
    }

    @Test
    void obtenerUnLibroQueNoEstaEnLaCopia() {
        when(repositorio.findById(99)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.obtenerPorId(99)).isInstanceOf(RecursoNoEncontradoException.class);
    }
}
