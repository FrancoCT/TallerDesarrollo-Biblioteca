package pe.edu.unu.biblioteca.prestamos.config;

import feign.RequestInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import pe.edu.unu.biblioteca.prestamos.security.TokenServicio;

@Configuration
public class FeignSeguridadConfig {

    // El único cliente Feign que queda es el de ms-libros (stock): siempre con el token de servicio,
    // porque solo el rol SERVICIO puede modificar el stock. ms-usuarios ya no se llama (copia local).
    @Bean
    public RequestInterceptor propagarToken(TokenServicio tokenServicio) {
        return template -> template.header("Authorization", "Bearer " + tokenServicio.obtener());
    }
}
