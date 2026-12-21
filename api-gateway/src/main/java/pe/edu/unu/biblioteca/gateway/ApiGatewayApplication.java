package pe.edu.unu.biblioteca.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

// API Gateway (Spring Cloud Gateway): enruta a los 4 microservicios, exige X-API-KEY en las rutas de ms-usuarios
// y ofrece un endpoint agregado (usuario + préstamos) que se degrada si ms-prestamos no responde.
@SpringBootApplication
public class ApiGatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(ApiGatewayApplication.class, args);
    }
}
