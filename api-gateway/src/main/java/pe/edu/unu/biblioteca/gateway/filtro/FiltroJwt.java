package pe.edu.unu.biblioteca.gateway.filtro;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.PathContainer;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;

// JWT Authorizer (documento 12): detiene la petición en el borde, antes de que llegue a un microservicio.
//   1. Extrae el token de "Authorization: Bearer <token>"
//   2. Verifica la firma HS256 con la clave compartida con ms-usuarios (que es quien lo emite)
//   3. Verifica el vencimiento (exp), el emisor (iss) y que no se use antes de tiempo (nbf)
//   4. Autorización por rol (RBAC): las acciones de bibliotecario exigen rol = BIBLIOTECARIO
//   Falla -> 401 Unauthorized (token ausente, inválido, manipulado o vencido) o 403 Forbidden (sin permiso)
//   Válido -> agrega X-User-Id y X-User-Role y reenvía al microservicio
@Component
public class FiltroJwt implements WebFilter, Ordered {

    public static final String USUARIO = "X-User-Id";
    public static final String ROL = "X-User-Role";
    private static final Duration DESFASE = Duration.ofSeconds(30);   // tolerancia de reloj (clock skew)

    private final MACVerifier verificador;
    private final String emisor;
    private final List<PathPattern> publicas;
    private final List<Regla> soloBibliotecario;
    private final Clock reloj;

    record Regla(HttpMethod metodo, PathPattern ruta) {
        boolean aplica(HttpMethod m, PathContainer p) { return metodo.equals(m) && ruta.matches(p); }
    }

    public FiltroJwt(@Value("${gateway.jwt.secreto}") String secreto,
                     @Value("${gateway.jwt.emisor}") String emisor,
                     @Value("${gateway.jwt.publicas}") List<String> publicas,
                     @Value("${gateway.jwt.solo-bibliotecario}") List<String> soloBibliotecario,
                     Clock reloj) throws JOSEException {
        this.verificador = new MACVerifier(secreto.getBytes(StandardCharsets.UTF_8));
        this.emisor = emisor;
        this.publicas = publicas.stream().map(PathPatternParser.defaultInstance::parse).toList();
        this.soloBibliotecario = soloBibliotecario.stream().map(r -> r.trim().split("\\s+"))
                .map(r -> new Regla(HttpMethod.valueOf(r[0]), PathPatternParser.defaultInstance.parse(r[1]))).toList();
        this.reloj = reloj;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        // Nadie puede mandar sus propias cabeceras X-User-*: solo las pone el gateway tras validar el token
        ServerWebExchange limpio = exchange.mutate()
                .request(r -> r.headers(h -> { h.remove(USUARIO); h.remove(ROL); })).build();
        var peticion = limpio.getRequest();
        PathContainer ruta = peticion.getPath().pathWithinApplication();
        boolean protegida = ruta.value().startsWith("/api/") && publicas.stream().noneMatch(p -> p.matches(ruta));
        if (!protegida || HttpMethod.OPTIONS.equals(peticion.getMethod())) {
            return chain.filter(limpio);
        }

        String cabecera = peticion.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (cabecera == null || !cabecera.startsWith("Bearer ")) {
            return responder(limpio.getResponse(), HttpStatus.UNAUTHORIZED, "Falta el token: envíe Authorization: Bearer <token>");
        }
        JWTClaimsSet claims;
        try {
            claims = validar(cabecera.substring(7).trim());
        } catch (TokenRechazado e) {
            return responder(limpio.getResponse(), HttpStatus.UNAUTHORIZED, e.getMessage());
        }

        String rol = String.valueOf(claims.getClaim("rol"));
        HttpMethod metodo = peticion.getMethod();
        if (soloBibliotecario.stream().anyMatch(r -> r.aplica(metodo, ruta)) && !"BIBLIOTECARIO".equals(rol)) {
            return responder(limpio.getResponse(), HttpStatus.FORBIDDEN, "Acceso denegado: se requiere rol BIBLIOTECARIO (su rol es " + rol + ")");
        }
        ServerWebExchange conUsuario = limpio.mutate()
                .request(r -> r.headers(h -> { h.set(USUARIO, claims.getSubject()); h.set(ROL, rol); })).build();
        return chain.filter(conUsuario);
    }

    JWTClaimsSet validar(String token) {
        SignedJWT jwt;
        try {
            jwt = SignedJWT.parse(token);   // un token "alg": "none" no es un JWS firmado: falla aquí
        } catch (ParseException e) {
            throw new TokenRechazado("Token mal formado");
        }
        if (!JWSAlgorithm.HS256.equals(jwt.getHeader().getAlgorithm())) {
            throw new TokenRechazado("Algoritmo no permitido: " + jwt.getHeader().getAlgorithm());
        }
        try {
            if (!jwt.verify(verificador)) {
                throw new TokenRechazado("Token inválido o manipulado: la firma no coincide");
            }
            JWTClaimsSet claims = jwt.getJWTClaimsSet();
            Instant ahora = reloj.instant();
            Date exp = claims.getExpirationTime();
            if (exp == null || ahora.isAfter(exp.toInstant().plus(DESFASE))) {
                throw new TokenRechazado("El token ha expirado");
            }
            Date nbf = claims.getNotBeforeTime();
            if (nbf != null && ahora.plus(DESFASE).isBefore(nbf.toInstant())) {
                throw new TokenRechazado("El token todavía no es válido (nbf)");
            }
            if (!emisor.equals(claims.getIssuer())) {
                throw new TokenRechazado("Emisor del token no confiable: " + claims.getIssuer());
            }
            return claims;
        } catch (JOSEException | ParseException e) {
            throw new TokenRechazado("Token inválido o manipulado");
        }
    }

    private Mono<Void> responder(ServerHttpResponse respuesta, HttpStatus estado, String mensaje) {
        respuesta.setStatusCode(estado);
        respuesta.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        if (estado == HttpStatus.UNAUTHORIZED) {
            respuesta.getHeaders().set(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        }
        String cuerpo = "{\"estado\":" + estado.value() + ",\"error\":\"" + estado.getReasonPhrase()
                + "\",\"mensaje\":\"" + mensaje.replace("\"", "'") + "\",\"origen\":\"api-gateway (JWT Authorizer)\"}";
        DataBuffer buffer = respuesta.bufferFactory().wrap(cuerpo.getBytes(StandardCharsets.UTF_8));
        return respuesta.writeWith(Mono.just(buffer));
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 1;   // justo después de la X-API-KEY
    }

    static class TokenRechazado extends RuntimeException {
        TokenRechazado(String mensaje) { super(mensaje); }
    }
}
