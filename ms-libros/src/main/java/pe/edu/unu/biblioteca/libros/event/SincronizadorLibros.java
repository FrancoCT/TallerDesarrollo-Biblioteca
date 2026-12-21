package pe.edu.unu.biblioteca.libros.event;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import pe.edu.unu.biblioteca.libros.entity.Libro;
import pe.edu.unu.biblioteca.libros.repository.LibroRepository;

import java.time.Clock;
import java.time.LocalDateTime;

// Al arrancar, publica TODOS los libros (libro.sincronizado). Así la copia de ms-prestamos se corrige sola
// si algún evento se perdió mientras RabbitMQ estaba caído, y un ms-prestamos nuevo recibe el catálogo completo.
@Slf4j
@Component
@RequiredArgsConstructor
public class SincronizadorLibros {

    private final LibroRepository libros;
    private final PublicadorLibros publicador;
    private final Clock clock;

    @Async
    @EventListener(ApplicationReadyEvent.class)
    @Transactional(readOnly = true)
    public void alIniciar() {
        LocalDateTime ahora = LocalDateTime.now(clock);
        int enviados = 0;
        for (Libro l : libros.findAll()) {
            if (publicador.publicar(LibroEvento.de(l, LibroEvento.SINCRONIZADO, ahora))) {
                enviados++;
            }
        }
        log.info("Sincronización inicial: {} libro(s) publicados", enviados);
    }
}
