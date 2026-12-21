package pe.edu.unu.biblioteca.prestamos.tarea;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pe.edu.unu.biblioteca.prestamos.event.PublicadorEventos;
import pe.edu.unu.biblioteca.prestamos.exception.ServicioNoDisponibleException;
import pe.edu.unu.biblioteca.prestamos.service.TareasService;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TareasProgramadasTest {

    @Mock TareasService tareasService;
    @Mock PublicadorEventos publicador;

    TareasProgramadas tareas;

    @BeforeEach
    void setUp() {
        tareas = new TareasProgramadas(tareasService, publicador);
    }

    @Test
    void siLaPrimeraSolicitudFallaLaSegundaIgualSeProcesa() {
        when(tareasService.solicitudesPorVencer()).thenReturn(List.of(1, 2));
        doThrow(new ServicioNoDisponibleException("ms-libros caído")).when(tareasService).vencerSolicitud(1);

        assertThatCode(() -> tareas.vencerSolicitudes()).doesNotThrowAnyException();

        verify(tareasService).vencerSolicitud(2);
    }

    @Test
    void siUnRecordatorioFallaLosDemasSiguen() {
        when(tareasService.prestamosQueVencenManana()).thenReturn(List.of(8, 9));
        doThrow(new ServicioNoDisponibleException("ms-usuarios caído")).when(tareasService).recordarVencimiento(8);

        tareas.recordarVencimientos();

        verify(tareasService).recordarVencimiento(9);
    }

    @Test
    void cerrarSancionesYReenviarEventosDelegan() {
        tareas.cerrarSanciones();
        tareas.reenviarEventos();

        verify(tareasService).marcarSancionesCumplidas();
        verify(publicador).reenviarPendientes();
    }
}
