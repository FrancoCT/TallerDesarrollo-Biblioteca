# Rediseño: de "monolito distribuido" a microservicios independientes

## Observaciones del docente

1. Los servicios dependían unos de otros: si uno se caía, los demás dejaban de funcionar.
2. El código era más complejo de lo que un microservicio necesita.
3. Todo pasaba por el bibliotecario (un administrador). En sistemas como Netflix o Temu
   el usuario se registra y opera por sí mismo.
4. Recomendación: validar que quien se registra sea estudiante (o docente) de la UNU.

## Qué estaba acoplado (línea base, commit `3b85a0e`)

| Llamada síncrona (Feign) | Si el otro se cae |
|---|---|
| ms-prestamos → ms-usuarios (datos del lector en cada préstamo, reserva, consulta y tarea) | 503 en casi todo ms-prestamos |
| ms-usuarios → ms-prestamos (RN08: ¿tiene pendientes? antes de desactivar) | no se puede desactivar ni cambiar el tipo |
| ms-prestamos → ms-libros (consultar y descontar/reponer stock) | no se puede prestar, devolver ni reservar |

Usuarios y préstamos dependían **el uno del otro**: una dependencia circular.

## Principios del rediseño

1. **Ningún servicio llama a otro mientras atiende una petición.** Cada uno guarda una
   *copia local* de lo que necesita de los demás, actualizada por **eventos de RabbitMQ**.
2. **La identidad viaja en el JWT.** Quien recibe una petición sabe quién es el usuario sin preguntarle a nadie.
3. **Cada servicio declara solo su propia topología** en RabbitMQ: el que publica declara el exchange;
   el que consume declara su cola. El que publica no sabe quién escucha.
4. **Autoservicio:** el lector se registra (validado contra el padrón de la UNU) y opera por su cuenta.

## Fases

| Fase | Qué cambia | Estado |
|---|---|---|
| 1 | ms-usuarios publica eventos `usuario.*`; ms-prestamos guarda la copia local `Lector` y deja de llamar a ms-usuarios | ✅ |
| 2 | ms-usuarios deja de llamar a ms-prestamos (RN08) | ✅ |
| 3 | Registro por cuenta propia validado contra el padrón + verificación por correo institucional | ✅ |
| 4 | Reserva y préstamo se unen en un solo flujo de autoservicio | pendiente |
| 5 | Copia local de libros en ms-prestamos; se quita el `PATCH /stock` | pendiente |
| 6 | Portal y prueba de apagado de cada servicio | pendiente |

## Fase 1: copia local del lector en ms-prestamos

```
 ms-usuarios ──(usuario.registrado / actualizado / desactivado)──► exchange biblioteca.eventos
                                                                          │ "usuario.*"
                                                                          ▼
                                                            prestamos.usuarios.q ──► ms-prestamos
                                                                                     tabla Lector
```

- **ms-usuarios** publica el estado completo del usuario después de cada commit
  (`event/UsuarioEvento`, `event/PublicadorUsuarios`). Si RabbitMQ no está, el usuario se guarda
  igual y solo queda un aviso en el log.
- **El JWT** ahora también lleva `nombres`, `apellidos` y `correo`.
- **ms-prestamos** guarda la copia en la tabla `Lector` (`lector/LectorService`), alimentada por dos fuentes:
  1. los eventos `usuario.*` (cola propia `prestamos.usuarios.q`, con DLQ);
  2. el JWT de cada petición de un lector (`lector/SincronizarLectorFiltro`). Si se perdió un evento,
     la copia se completa sola la próxima vez que el lector entra.
     El token **nunca** reactiva a un lector desactivado.
- Un evento o token **más viejo** que la copia se ignora (columna `LecActualizadoEn`).
- Se eliminaron `UsuarioClient`, `UsuarioGateway` y el cliente simulado de usuarios.
- **ms-notificaciones** es ahora la única dueña de `notificaciones.q` y se enlaza solo a
  `prestamo.*`, `devolucion.*`, `sancion.*` y `reserva.*` (antes recibía todo con `#`).

> Si tu RabbitMQ local ya tenía el binding antiguo `#` de `notificaciones.q`, recrea el contenedor
> (`docker compose down` y `docker compose up -d`): RabbitMQ no guarda volumen con nombre.

## Fase 2: ms-usuarios ya no llama a ms-prestamos

Antes, para desactivar a un lector (o quitarle el rol a un bibliotecario), ms-usuarios preguntaba a
ms-prestamos si tenía préstamos o reservas pendientes (RN08). Si ms-prestamos estaba caído, respondía **503**.

Ahora **cada servicio aplica sus propias reglas**:

- ms-usuarios desactiva la cuenta sin preguntar a nadie y publica `usuario.desactivado`.
- ms-prestamos recibe el evento, marca al lector como inactivo en su copia y desde ese momento
  rechaza nuevos préstamos y reservas (RN05). Los préstamos que el lector ya tenía siguen controlados
  por ms-prestamos: aparecen en *vencidos*, generan sanción al devolverse tarde, etc.
- Se eliminaron `PrestamosClient`, `PrestamosGateway`, `FeignConfig`, `ServicioNoDisponibleException` y
  la dependencia de OpenFeign en ms-usuarios, y el endpoint `GET /api/prestamos/usuario/{id}/pendientes`
  en ms-prestamos. **ms-usuarios no tiene ningún cliente HTTP hacia otros servicios.**

## Fase 3: el lector crea su cuenta solo (padrón + correo institucional)

Antes el bibliotecario registraba a cada lector y le entregaba una contraseña inicial; si alguien la
olvidaba, tenía que ir al mostrador. Ahora, como en cualquier servicio en línea, **el usuario se
registra y recupera su contraseña por sí mismo**. Para probar que es de la UNU se usan dos cosas:

1. **El padrón** (`PadronUniversitario`, migración `V2` de ms-usuarios): copia del sistema académico con
   código, DNI, nombres, correo institucional, tipo (ALUMNO o DOCENTE) y si está vigente en el periodo.
   Hay que escribir el código **y** el DNI, y deben coincidir. Los nombres, el correo y el tipo **no los
   escribe el usuario**: se toman del padrón.
2. **El correo institucional**: se envía un código de 6 dígitos y la cuenta no puede iniciar sesión hasta
   ingresarlo. Así, conocer el código y el DNI de otra persona no basta para usar su cuenta.

```
 portal /registro ──► POST /api/auth/registro {código, DNI, contraseña}
                         ms-usuarios: ¿está en el padrón y vigente? ─ no ─► 409 NO_FIGURA_EN_PADRON / NO_VIGENTE
                         guarda la cuenta + Verificacion(hash del código, vence en 15 min)
                         publica cuenta.codigo-verificacion ──► ms-notificaciones ──► correo con el código
 portal (paso 2) ──► POST /api/auth/verificar {código univ., código}
                         borra la Verificacion, publica usuario.registrado (ms-prestamos guarda su copia)
                         y devuelve el token: el lector ya está dentro
```

Los docentes siguen la **misma lógica** que los alumnos (están en el padrón con tipo DOCENTE).

| Endpoint (todos públicos) | Qué hace |
|---|---|
| `POST /api/auth/registro` | valida contra el padrón y envía el código (201) |
| `POST /api/auth/verificar` | activa la cuenta e inicia sesión (200 + token) |
| `POST /api/auth/reenviar-codigo` | código nuevo; el anterior deja de servir (máx. uno por minuto) |
| `POST /api/auth/recuperar` | código para cambiar la contraseña (202; responde igual aunque el correo no exista) |
| `POST /api/auth/restablecer` | nueva contraseña con el código; también desbloquea la cuenta (204) |

Reglas de seguridad: solo se guarda el **hash** del código; 5 intentos como máximo; vence en 15 minutos;
un código por minuto. En el historial de ms-notificaciones el código queda oculto (`******`).

**Lo que deja de hacer el bibliotecario:** registrar lectores, editar sus datos (vienen del padrón) y
restablecer contraseñas. Se eliminaron `POST /api/usuarios`, `PUT /api/usuarios/{id}`,
`POST /api/usuarios/{id}/restablecer-password`, `GeneradorPassword` y en el portal `FormularioUsuario` y
`ModalClave`. Sigue pudiendo **buscar** cuentas y **activarlas o desactivarlas**. Las cuentas de
bibliotecario (personal, no están en el padrón) se crean en la base de datos.

**ms-notificaciones** se enlaza también a `cuenta.*` (eventos `CODIGO_VERIFICACION` y
`CODIGO_RECUPERACION`, migración `V2`). Si está apagado, el registro **igual responde 201**: el mensaje
espera en la cola y el correo sale cuando vuelve.

Datos de prueba del padrón (aún sin cuenta):

| Código | DNI | Persona | Resultado esperado |
|---|---|---|---|
| 2026000101 | 71000101 | Lucía Mendoza Ruiz (ALUMNO) | se registra |
| 2026000102 | 71000102 | Diego Flores Huamán (ALUMNO) | se registra (lo usa la prueba de integración) |
| 2019000103 | 71000103 | Carmen Torres Vela (DOCENTE) | se registra |
| 2018000104 | 71000104 | Hugo Ramírez Salas (egresado) | 409 `NO_VIGENTE` |

Los códigos se leen en Mailpit: <http://localhost:8025>.
