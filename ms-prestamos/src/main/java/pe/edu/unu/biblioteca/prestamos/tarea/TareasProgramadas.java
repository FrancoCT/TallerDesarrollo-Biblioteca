package pe.edu.unu.biblioteca.prestamos.tarea;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import pe.edu.unu.biblioteca.prestamos.event.PublicadorEventos;
import pe.edu.unu.biblioteca.prestamos.service.TareasService;

import java.util.List;
import java.util.function.Consumer;

// Solo orquesta: cada elemento en su propio try/catch para que uno que falla no detenga a los demás.
// Sin usuario en sesión: las llamadas Feign usan el token de servicio (FeignSeguridadConfig).
@Slf4j
@Component
@RequiredArgsConstructor
public class TareasProgramadas {

    private final TareasService tareasService;
    private final PublicadorEventos publicador;

    // RN09, CP-22: cada hora
    @Scheduled(cron = "${tareas.solicitudes-vencidas.cron}", zone = "${tareas.zona}")
    public void vencerSolicitudes() {
        procesar("Solicitudes no recogidas", tareasService.solicitudesPorVencer(), tareasService::vencerSolicitud);
    }

    // RF11: diaria 08:00
    @Scheduled(cron = "${tareas.recordatorio.cron}", zone = "${tareas.zona}")
    public void recordarVencimientos() {
        procesar("Recordatorios de vencimiento", tareasService.prestamosQueVencenManana(),
                tareasService::recordarVencimiento);
    }

    // Diaria 00:05
    @Scheduled(cron = "${tareas.sanciones.cron}", zone = "${tareas.zona}")
    public void cerrarSanciones() {
        try {
            int n = tareasService.marcarSancionesCumplidas();
            log.info("Sanciones marcadas como CUMPLIDA: {}", n);
        } catch (RuntimeException e) {
            log.error("Falló el cierre de sanciones", e);
        }
    }

    // RNF09, CP-15: cada 30 s
    @Scheduled(fixedDelayString = "${tareas.outbox.intervalo-ms}")
    public void reenviarEventos() {
        try {
            publicador.reenviarPendientes();
        } catch (RuntimeException e) {
            log.error("Falló el reenvío de eventos pendientes", e);
        }
    }

    private void procesar(String tarea, List<Integer> codigos, Consumer<Integer> accion) {
        int fallidos = 0;
        for (Integer codigo : codigos) {
            try {
                accion.accept(codigo);
            } catch (RuntimeException e) {
                fallidos++;
                log.warn("{}: falló el elemento {} ({}); se reintentará en la próxima ejecución",
                        tarea, codigo, e.getMessage());
            }
        }
        if (!codigos.isEmpty()) {
            log.info("{}: {} procesados, {} fallidos", tarea, codigos.size() - fallidos, fallidos);
        }
    }
}
