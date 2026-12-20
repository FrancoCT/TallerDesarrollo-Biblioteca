package pe.edu.unu.biblioteca.notificaciones;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

// El listener no arranca: la carga del contexto no debe consumir notificaciones.q
@SpringBootTest(properties = "spring.rabbitmq.listener.simple.auto-startup=false")
class MsNotificacionesApplicationTests {

	@Test
	void contextLoads() {
	}

}
