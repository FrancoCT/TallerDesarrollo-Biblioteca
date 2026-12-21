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
| 4 | Reserva y préstamo se unen en un solo flujo de autoservicio | ✅ |
| 5 | Copia local de libros en ms-prestamos; se quita el `PATCH /stock` | ✅ |
| 6 | Portal y prueba de apagado de cada servicio | ✅ |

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

1. **Los padrones** (`PadronAlumno` y `PadronPersonal`, ver abajo): copias locales de los registros de la
   universidad con código, DNI, nombres, correo institucional y si la persona está vigente.
   Hay que escribir el código **y** el DNI, y deben coincidir. Los nombres, el correo y el tipo **no los
   escribe el usuario**: se toman del padrón.
2. **El correo institucional**: se envía un código de 6 dígitos y la cuenta no puede iniciar sesión hasta
   ingresarlo. Así, conocer el código y el DNI de otra persona no basta para usar su cuenta.

```
 portal /registro ──► POST /api/auth/registro {código, DNI, contraseña}
                         ms-usuarios: ¿está en un padrón y vigente? ─ no ─► 409 NO_FIGURA_EN_PADRON / NO_VIGENTE
                         guarda la cuenta + Verificacion(hash del código, vence en 15 min)
                         publica cuenta.codigo-verificacion ──► ms-notificaciones ──► correo con el código
 portal (paso 2) ──► POST /api/auth/verificar {código univ., código}
                         borra la Verificacion, publica usuario.registrado (ms-prestamos guarda su copia)
                         y devuelve el token: el lector ya está dentro
```

### Dos padrones, según su fuente real

| | `PadronAlumno` | `PadronPersonal` |
|---|---|---|
| Viene de | sistema académico (matrícula) | RR.HH. |
| Condición | matriculado en el periodo | en actividad |
| Quién crea su cuenta | el alumno, solo | **DOCENTE**: él mismo, con la misma lógica que el alumno · **BIBLIOTECARIO**: lo da de alta otro bibliotecario · **ADMINISTRATIVO**: no tiene cuenta |

El registro busca primero en el padrón de alumnos y luego en el de personal (migración `V3`, que reemplaza
al padrón único de `V2`).

| Endpoint (todos públicos) | Qué hace |
|---|---|
| `POST /api/auth/registro` | valida contra los padrones y envía el código (201) |
| `POST /api/auth/verificar` | activa la cuenta e inicia sesión (200 + token) |
| `POST /api/auth/reenviar-codigo` | código nuevo; el anterior deja de servir (máx. uno por minuto) |
| `POST /api/auth/recuperar` | código para cambiar la contraseña (202; responde igual aunque el correo no exista) |
| `POST /api/auth/restablecer` | nueva contraseña con el código; también desbloquea la cuenta (204) |
| `POST /api/auth/activar` | el bibliotecario dado de alta crea su contraseña con el código (200 + token) |

### Alta de bibliotecarios

Los bibliotecarios son pocos y administran el sistema, así que **no se registran solos**:

1. Un bibliotecario, en *Gestión de usuarios → Dar de alta bibliotecario*, escribe **solo el código** del
   colega (`POST /api/usuarios/bibliotecarios`). Debe figurar en el padrón de personal como BIBLIOTECARIO y en
   actividad; nombres y correo institucional salen de ahí.
2. La cuenta se crea con una contraseña aleatoria que nadie conoce, y al colega le llega un código
   (`cuenta.codigo-activacion`, vigente 24 horas).
3. El colega entra a *Activa tu cuenta* (`/activar`), escribe su código, el del correo y **su propia
   contraseña**. Nadie ve ni entrega contraseñas.

El primer bibliotecario (Rosa) viene en los datos semilla, y sigue la regla de que siempre quede al menos uno activo.

Reglas de seguridad: solo se guarda el **hash** del código; 5 intentos como máximo; vence en 15 minutos
(24 horas el de activación); un código por minuto. En el historial de ms-notificaciones el código queda
oculto (`******`).

**Lo que deja de hacer el bibliotecario:** registrar lectores, editar sus datos (vienen del padrón) y
restablecer contraseñas. Se eliminaron `POST /api/usuarios`, `PUT /api/usuarios/{id}`,
`POST /api/usuarios/{id}/restablecer-password`, `GeneradorPassword` y en el portal `FormularioUsuario` y
`ModalClave`. Sigue pudiendo **buscar** cuentas, **activarlas o desactivarlas** y **dar de alta bibliotecarios**.

**ms-notificaciones** se enlaza también a `cuenta.*` (eventos `CODIGO_VERIFICACION`, `CODIGO_RECUPERACION`
y `CODIGO_ACTIVACION`, migraciones `V2` y `V3`). Si está apagado, el registro **igual responde 201**: el
mensaje espera en la cola y el correo sale cuando vuelve.

Datos de prueba de los padrones (aún sin cuenta):

| Código | DNI | Persona | Padrón | Resultado esperado |
|---|---|---|---|---|
| 2026000101 | 71000101 | Lucía Mendoza Ruiz | alumnos | se registra |
| 2026000102 | 71000102 | Diego Flores Huamán | alumnos | se registra (lo usa la prueba de integración) |
| 2018000104 | 71000104 | Hugo Ramírez Salas | alumnos, no matriculado | 409 `NO_VIGENTE` |
| 2019000103 | 71000103 | Carmen Torres Vela | personal, DOCENTE | se registra |
| 2012000107 | 71000107 | Raúl Ching Soto | personal, DOCENTE sin actividad | 409 `NO_VIGENTE` |
| 2015000105 | 71000105 | Marco Quispe Lazo | personal, BIBLIOTECARIO | 409 `SOLO_LECTORES` si se registra solo; lo da de alta Rosa |
| 2016000106 | 71000106 | Julia Paredes Ramos | personal, ADMINISTRATIVO | 409 `SOLO_LECTORES` |

Los códigos se leen en Mailpit: <http://localhost:8025>.

## Fase 4: un solo flujo de autoservicio (solicitud → recojo → devolución)

Antes había dos caminos para el mismo préstamo: la **reserva** del lector (CU-11 y CU-12, tabla `Reserva`) y
el **préstamo directo** del bibliotecario en el mostrador (CU-06). Ahora todo préstamo empieza con el lector:

```
lector solicita en el portal ──► SOLICITADO ──(muestra el código R-000123 y su DNI)──► ACTIVO ──► DEVUELTO
                                    │                                                      └──► DEVUELTO_CON_RETRASO
                                    ├── el lector cancela ──► CANCELADO
                                    └── pasan 48 h sin recoger ──► EXPIRADO (tarea cada hora)
```

- **Se elimina CU-06** (préstamo directo): el bibliotecario ya no decide qué presta. Solo **entrega** lo que el
  lector pidió y **recibe** devoluciones.
- **CU-11 y CU-12 se funden** en una sola tabla `Prestamo` con estados `SOLICITADO`, `ACTIVO`, `DEVUELTO`,
  `DEVUELTO_CON_RETRASO`, `CANCELADO` y `EXPIRADO`. Desaparecen `Reserva`, `ReservaService`, `ReservaController`
  y `/api/reservas`.
- El **plazo del préstamo (RN02) empieza al recoger**, no al solicitar.
- RN01 cuenta `SOLICITADO + ACTIVO`; RN06 no deja repetir un libro en esos dos estados (índice único
  `uk_pre_en_curso_lector_libro`).
- El stock se descuenta **al solicitar** y se repone al cancelar, al expirar o al devolver.

Endpoints de ms-prestamos:

| Método y ruta | Quién | Qué hace |
|---|---|---|
| `POST /api/prestamos` `{isbn}` | lector | solicita; 201 con `codigoRecojo` y `fechaLimiteRecojo` |
| `PATCH /api/prestamos/{id}/cancelar` | lector (dueño) | cancela mientras está `SOLICITADO` |
| `GET /api/prestamos/recojo/{R-000123}` | bibliotecario | datos del lector y del libro para verificar identidad |
| `POST /api/prestamos/{id}/entrega` `{documento}` | bibliotecario | DNI o código del lector (RN10) → `ACTIVO` |
| `PUT /api/prestamos/{id}/devolucion` | bibliotecario | sin cambios (RN07) |
| `GET /api/prestamos/usuario/{id}` | lector / bibliotecario | una sola lista + `solicitudesPendientes` |

**Migración `V4`:** las reservas existentes se convierten en filas de `Prestamo` (PENDIENTE → `SOLICITADO`,
CANCELADA → `CANCELADO`, VENCIDA → `EXPIRADO`); las ENTREGADAS ponen su código en el préstamo que ya tenían.
Después se borra la tabla `Reserva`. Se probó primero sobre una base de prueba y luego sobre la de Docker.

**ms-notificaciones no cambia de contrato:** la solicitud sigue viajando como `reserva.registrada` /
`reserva.vencida` con `resNumero` = código de recojo. Solo cambió el texto del correo ("Solicitud R-000123
registrada").

**Portal:** el catálogo dice "Solicitar"; "Mis reservas" se une a "Mis préstamos" (pestañas *Por recoger*,
*Activos* e *Historial*); el mostrador pierde "Registrar préstamo" y su búsqueda principal es por código de
recojo.

Prueba en vivo (por nginx `:8080`):

| Paso | Resultado |
|---|---|
| Rosa (bibliotecaria) hace `POST /api/prestamos` | 403 |
| Luis solicita *Effective Java* | 201 `R-000005`, stock 2 → 1, correo "Solicitud R-000005 registrada" |
| Luis lo vuelve a solicitar | 409 RN06 |
| Rosa entrega con un DNI ajeno / con el de Luis | 409 RN10 / 200 `ACTIVO`, vence en 14 días, stock sin cambio |
| Rosa registra la devolución | 200 `DEVUELTO`, stock 1 → 2 |
| Ana intenta cancelar una solicitud de Luis | 403 `PRESTAMO_AJENO` |
| Luis cancela su solicitud | 204, stock repuesto |
| Tarea de vencimiento (cron cada 15 s solo para la prueba) | `R-000002` → `EXPIRADO`, stock repuesto, correo "Tu solicitud R-000002 venció" |
| ms-notificaciones apagado, Ana solicita | 201; el correo llegó ~15 s después de volver a encenderlo |

## Fase 5: ms-prestamos ya no llama a ms-libros

Era la última llamada síncrona. Antes, al solicitar, ms-prestamos pedía el libro a ms-libros y le ordenaba
descontar un ejemplar (`PATCH /api/libros/{id}/stock` con un token de servicio). Si ms-libros estaba caído,
nadie podía solicitar, cancelar ni devolver.

Ahora cada servicio es dueño de un dato distinto:

| Dato | Dueño | Cómo lo conoce el otro |
|---|---|---|
| título, autor, ubicación, **total** de ejemplares, activo/baja | ms-libros | evento `libro.*` → tabla `LibroCopia` en ms-prestamos |
| ejemplares **en uso** (`SOLICITADO` + `ACTIVO`) | ms-prestamos | evento `ejemplares.actualizados` → columna `LibEnUso` en ms-libros |

```
 ms-libros ──(libro.registrado / actualizado / sincronizado)──► prestamos.libros.q ──► ms-prestamos (LibroCopia)
 ms-libros ◄── libros.ejemplares.q ◄──(ejemplares.actualizados {libCodigo, enUso})── ms-prestamos (outbox)
```

- **Disponibles = total − en uso.** ms-prestamos lo calcula con sus propios préstamos; ms-libros con el
  número que le llega. Al solicitar, ms-prestamos bloquea la fila de `LibroCopia` (`PESSIMISTIC_WRITE`) para que
  dos solicitudes del último ejemplar no pasen a la vez (RN03).
- `ejemplares.actualizados` lleva el **conteo absoluto**, no "+1/−1": si llega repetido no cambia nada, y uno más
  viejo que el último aplicado se ignora. Sale por el outbox de ms-prestamos: no se pierde aunque RabbitMQ esté caído.
- Si ms-libros está apagado, el aviso **espera en su cola** y se aplica al encender.
- Al arrancar, ms-libros vuelve a publicar todo el catálogo (`libro.sincronizado`): si se perdió algún evento
  `libro.*`, la copia se corrige sola.
- **RN08** (no reducir el total ni dar de baja con ejemplares en uso) sigue en ms-libros, con el `LibEnUso` recibido.

Se eliminó: `LibroClient`, `LibroGateway`, el cliente simulado, `FeignSeguridadConfig`, `TokenServicio`, el
`JwtEncoder` de ms-prestamos, la dependencia OpenFeign, `ServicioNoDisponibleException` (ms-prestamos ya no
depende de nadie para responder) y, en ms-libros, `PATCH /api/libros/{id}/stock`, `StockRequest`,
`descontarUno`/`reponerUno` y el rol `SERVICIO`.

**Migraciones:** `V5__copia_local_de_libros.sql` (ms-prestamos: tabla `LibroCopia` con los 8 libros de prueba) y
`V2__ejemplares_en_uso.sql` (ms-libros: `LibEnUso = LibStockTotal − LibStockDisponible`).

**Simulación:** `bash pruebas/ejecutar.sh fase5` muestra cada petición, su respuesta y cómo ve el libro cada
microservicio en su propia BD. Resultado:

| Paso | Resultado |
|---|---|
| Luis solicita *The Clean Coder* | 201 `R-000005`; en ms-libros en uso 0 → 1, disponibles 3 → 2 |
| Luis cancela | 204; disponibles 2 → 3 |
| **ms-libros apagado**: catálogo / Luis solicita | 502 / **201** `R-000006`; `libros.ejemplares.q` con 1 mensaje |
| ms-libros encendido | cola en 0, disponibles 2, "Sincronización inicial: 8 libro(s) publicados" |
| Rosa entrega con el DNI de Luis y recibe la devolución | 200 `ACTIVO` / 200 `DEVUELTO`; disponibles 2 → 3 |
| Rosa cambia la ubicación en ms-libros | `LibroCopia` de ms-prestamos pasa a `EST-09-Z` sin llamadas |
| Rosa da de baja *Refactoring* → Luis lo solicita | 409 RN03 "Libro no disponible: está dado de baja" |
| Reducir el total de un libro con 2 en uso a 1 | 409 RN08 |
| `PATCH /api/libros/5/stock` | 404 `RUTA_NO_ENCONTRADA` |
| Correos | "Solicitud R-000005/6 registrada", comprobante y devolución del préstamo 16 |

Pruebas: ms-prestamos 125 y ms-libros 105, todas pasan con la cobertura exigida.

## Fase 6: el portal tampoco junta servicios, y se apaga cada uno

Dos pantallas del bibliotecario llamaban a dos microservicios para una sola tarea:

| Pantalla | Antes | Ahora |
|---|---|---|
| Mostrador | `GET /api/usuarios/codigo/{c}` (ms-usuarios) y luego `GET /api/prestamos/usuario/{id}` | `GET /api/prestamos/lector/{codigo}`: lector (copia local) + situación en una sola respuesta |
| Vencidos → "Atender" | `GET /api/usuarios/{id}` para obtener el código universitario | `codigoUniversitario` viene en `GET /api/prestamos/vencidos` |

Con eso, **cada pantalla depende de un solo microservicio**. Si uno se apaga, solo fallan sus pantallas y el
portal muestra "Servicio no disponible" (el proxy responde 502).

| Servicio apagado | Deja de funcionar | Sigue funcionando |
|---|---|---|
| ms-usuarios | iniciar sesión, registrarse, gestión de usuarios | con la sesión abierta: catálogo, solicitar, mostrador (entrega y devolución), vencidos |
| ms-libros | catálogo y gestión de libros | solicitar, mis préstamos (títulos de la copia local), mostrador, reportes; al volver se pone al día por su cola |
| ms-prestamos | solicitar y todo lo de préstamos | login, catálogo, gestión de libros; los cambios esperan en `prestamos.libros.q` |
| ms-notificaciones | nada visible: el correo se atrasa | todo; los correos se envían al volver |

### Simulación en el navegador

**Doble clic en `pruebas/SIMULAR-EN-NAVEGADOR.bat`**: se abren dos ventanas de Chrome (Luis, lector, a la izquierda;
Rosa, bibliotecaria, a la derecha) que usan el portal solas con Playwright. Una barra inferior explica cada paso y
cada botón se resalta antes de pulsarlo. En medio se apagan ms-libros y ms-usuarios con Docker.

| Paso | Lo que se ve |
|---|---|
| 1 | Luis busca «The Clean Coder», lo solicita y recibe su código de recojo; lo ve en *Por recoger* |
| 2 | Rosa busca el código en el mostrador, verifica el DNI y entrega; Luis lo ve en *Activos* |
| 3 | Mailpit muestra los correos de la solicitud y del comprobante |
| 4 | **ms-libros apagado**: el catálogo avisa que no está disponible, pero *Mis préstamos* funciona y Rosa recibe la devolución; al volver, el catálogo está al día |
| 5 | **ms-usuarios apagado**: Luis (con sesión abierta) solicita otro libro, Rosa encuentra a Luis en el mostrador; solo el login de Ana muestra «Servicio no disponible» |
| 6 | Luis cancela su solicitud; la simulación borra sus préstamos de prueba |

Resultado: la simulación terminó completa, sin errores. Para ir más despacio: `set LENTO=2` antes de ejecutarla.

### Pruebas automáticas

Las simulaciones se lanzan con **doble clic en `pruebas/EJECUTAR-PRUEBAS.bat`**, que abre una ventana de Git Bash
donde se ve cada paso (o `bash pruebas/ejecutar.sh [simulaciones|fase5|fase6|unitarias|todas]`). Cada comprobación se marca ✔ o ✘ y
al final hay un resumen.

| Script | Qué prueba |
|---|---|
| `pruebas/ejecutar.sh unitarias` | Maven de los 4 microservicios: JUnit + cobertura mínima de JaCoCo |
| `pruebas/simulacion-fase5.sh` | copia local de libros y ejemplares en uso por eventos (con ms-libros apagado) |
| `pruebas/simulacion-fase6.sh` | apaga **cada** microservicio, uno por uno, y comprueba lo que sigue funcionando y que se ponga al día al volver |

Las simulaciones dejan la base de datos como estaba: borran los préstamos que crean y restauran lo que editan.

**Resultados:** ms-prestamos 129/129 pruebas (cobertura cumplida); simulación de la fase 5: 29/29 verificaciones.

**Corrección encontrada con la simulación:** el RabbitMQ local conservaba el binding antiguo `#` de
`notificaciones.q`, así que ms-notificaciones recibía también `libro.*`, `usuario.*` y `ejemplares.*` y los mandaba a
su DLQ. Ningún servicio lo declara ya; se borró de la instancia (`DELETE /api/bindings/%2F/e/biblioteca.eventos/q/notificaciones.q/%23`).
Un RabbitMQ recién creado no lo tiene.

## Actividad 5 (Kafka): topic con `retention.ms=60000`

Enunciado: *configurar un topic con `retention.ms=60000` (1 min) y verificar que los mensajes se borran tras ese
tiempo.* Se aplica a ms-usuarios y ms-prestamos.

### Diseño: Kafka en paralelo

RabbitMQ sigue moviendo los datos entre servicios (copias locales, outbox, notificaciones). **Además**, cada evento
real se copia en un topic de Kafka propio de su servicio:

| Topic | Lo crea | Qué se escribe | Clave |
|---|---|---|---|
| `usuarios.eventos` | ms-usuarios (`kafka/KafkaConfig`) | eventos `usuario.*` (alta, cambios, activar/desactivar) | `usuario-N` |
| `prestamos.eventos` | ms-prestamos (`kafka/KafkaConfig`) | lo que el outbox confirma en RabbitMQ (solicitudes, préstamos, `ejemplares.*`) | `usuario-N` o `libro-N` |

- Cada topic se crea al arrancar el servicio con un bean `NewTopic`: 3 particiones, `retention.ms=60000`,
  `segment.ms=10000` (Kafka solo borra segmentos cerrados; con 10 s el segmento se cierra pronto).
- El broker revisa la retención cada 10 s (`KAFKA_LOG_RETENTION_CHECK_INTERVAL_MS=10000`; por defecto son 5 min),
  así que los mensajes desaparecen entre los 60 y los ~80 s.
- La clave hace que los eventos de un mismo usuario o libro vayan a la misma partición, en orden.
- Los eventos `cuenta.*` **no** se copian: llevan el código de verificación de 6 dígitos.
- Si Kafka está caído, el servicio sigue funcionando: `max.block.ms=2000` y el error solo se registra en el log.
- `docker-compose.yml`: servicios `kafka` (`apache/kafka:4.1.0`, modo KRaft; `kafka:19092` dentro de Docker,
  `localhost:9092` desde Windows) y `kafka-ui` en **http://localhost:8090**.

### Simulación en el navegador

**Doble clic en `pruebas/SIMULAR-KAFKA.bat`**: a la izquierda, el portal; a la derecha, Kafka UI.

| Paso | Lo que se ve |
|---|---|
| 0 | La configuración de cada topic: `retention.ms = 60000` (1 minuto); los dos topics empiezan vacíos |
| 1 | Rosa activa y vuelve a desactivar a Pedro → 2 mensajes en `usuarios.eventos` con clave `usuario-8` |
| 2 | Luis solicita «The Clean Coder» y la cancela → mensajes en `prestamos.eventos` (`usuario-3`, `libro-5`) |
| 3 | Cuenta regresiva: cada 10 s se recarga la lista de topics y se ve cuántos mensajes quedan |
| 4 | Los dos topics quedan en 0 y el primer offset avanzó: Kafka los borró por tiempo, sin que nadie los leyera |

### Verificación desde la consola

```bash
docker exec rediseno-kafka-1 /opt/kafka/bin/kafka-configs.sh --bootstrap-server localhost:9092 --entity-type topics --entity-name usuarios.eventos --describe
docker exec rediseno-kafka-1 /opt/kafka/bin/kafka-get-offsets.sh --bootstrap-server localhost:9092 --topic usuarios.eventos --time -2   # primer offset
docker exec rediseno-kafka-1 /opt/kafka/bin/kafka-get-offsets.sh --bootstrap-server localhost:9092 --topic usuarios.eventos --time -1   # siguiente a escribir
```

(En Git Bash, anteponer `MSYS_NO_PATHCONV=1`.) Mensajes retenidos = siguiente − primero; pasado el minuto es 0.

**Resultados:**
- Con la API: `usuarios.eventos` pasó de 0 a 2 mensajes retenidos y `prestamos.eventos` de 0 a 5. A los 90 s,
  primer offset = siguiente offset en los dos, es decir, 0 retenidos.
- La simulación del navegador, ensayada sin ventanas (`HEADLESS=1`), terminó con «VERIFICADO»: los mensajes se borraron en unos 95 s.
- Maven: ms-usuarios 94/94 y ms-prestamos 132/132, con la cobertura mínima cumplida.

## Actividad 6 (Kafka): log compaction

Enunciado: *crear un topic con `cleanup.policy=compact`, publicar varios valores para la misma clave y confirmar que
solo queda el último valor.* Se agrega un topic **de estado** a cada servicio, además del historial de la actividad 5:

| Topic | Servicio | Clave | Valor que se conserva |
|---|---|---|---|
| `usuarios.estado` | ms-usuarios | `usuario-N` | el último `UsuarioEvento` de la cuenta (estado completo, sin contraseña) |
| `prestamos.ejemplares` | ms-prestamos | `libro-N` | el último `ejemplares.actualizados` del libro (número absoluto en uso) |

- `cleanup.policy=compact`, 1 partición, `segment.ms=10000`, `min.cleanable.dirty.ratio=0.01`, `min.compaction.lag.ms=0`.
- **Comprobado en vivo:** Kafka nunca compacta el segmento activo. El segmento se cierra cuando llega un mensaje
  después de los 10 s; recién entonces el *log cleaner* deja un solo valor por clave. Ejemplo real: los 4 valores de
  `usuario-8` (offsets 3–6) quedaron en uno solo (offset 6, `activo=false`).
- Las pruebas de Maven escriben en topics `pruebas.*` (`src/test/resources/config/application.properties`), así no
  dejan usuarios de prueba para siempre en un topic compactado.

## API Gateway (documento 11)

Nuevo microservicio **`api-gateway`** (Spring Cloud Gateway 2025.1, WebFlux) en el **puerto 8000**:

| Función | Cómo |
|---|---|
| Enrutamiento | `/api/auth/**`, `/api/usuarios/**` → ms-usuarios; `/api/prestamos/**` → ms-prestamos; `/api/libros/**`, `/api/categorias/**` → ms-libros; `/api/notificaciones/salud` → `/actuator/health` de ms-notificaciones |
| Seguridad (paso 2.2) | `FiltroApiKey`: las rutas de ms-usuarios, ms-prestamos y ms-libros (`/api/auth`, `/api/usuarios`, `/api/prestamos`, `/api/libros`, `/api/categorias`) y `/api/gateway/**` exigen `X-API-KEY: clave2026`; sin ella → **403 Forbidden** (el portal no pasa por el gateway: no le afecta) |
| Agregación (paso 2.3) | `GET /api/gateway/usuarios/{id}/perfil-completo`: consulta en paralelo ms-usuarios y ms-prestamos y devuelve un solo JSON |
| Degradación (paso 3.2) | si ms-prestamos está caído o tarda más de 3 s → `"prestamos": "No disponible temporalmente"` (200, no 500) |
| Servicio caído | una ruta hacia un servicio apagado responde **503** con el nombre del servicio (`ManejadorServicioCaido`) |
| Tabla de rutas | `GET /actuator/gateway/routes` (solo lectura) |

El portal sigue entrando por nginx (8080); el gateway es la puerta para clientes externos (curl, Postman, otras apps).

### JWT Authorizer (documento 12)

ms-usuarios firma el token al hacer login (HS256, `iss=ms-usuarios`, `sub` = código del usuario, `rol`); el
gateway lo valida en `FiltroJwt` **antes** de enrutar a cualquier servicio, con el mismo `JWT_SECRETO`:

| Caso | Respuesta del gateway |
|---|---|
| Sin `Authorization: Bearer` (salvo `/api/auth/**` y `/api/notificaciones/salud`) | **401** |
| Firma alterada, token vencido, otro emisor, `alg: none` | **401** |
| Rol sin permiso (reglas `gateway.jwt.solo-bibliotecario`, p. ej. un DOCENTE en `/api/prestamos/vencidos`) | **403** |
| Token válido | pasa, y el gateway añade `X-User-Id` y `X-User-Role` (borra las que envíe el cliente) |

### Evidencias (capturas y Word)

**Doble clic en `pruebas/TOMAR-EVIDENCIAS.bat`** (unos 8 minutos): Chrome usa el portal y Kafka UI, hace las
peticiones reales al gateway con curl y guarda las capturas por separado en `evidencias/ms-usuarios/` y
`evidencias/ms-prestamos/`; al final arma `Evidencias-ms-usuarios.docx` y `Evidencias-ms-prestamos.docx`.

| ms-usuarios | ms-prestamos |
|---|---|
| Kafka act. 5: código, `retention.ms`, mensajes y topic vacío al minuto | Kafka act. 5: código, `retention.ms`, mensajes y topic vacío al minuto |
| Kafka act. 6: `usuarios.estado` antes y después de compactar | Kafka act. 6: `prestamos.ejemplares` antes y después de compactar |
| Gateway paso 3: sin clave 403, con clave 200, agregado, ms-prestamos apagado → degradación | Gateway: rutas, enrutamiento a ms-prestamos, ms-libros y ms-notificaciones, ms-prestamos apagado → 503 |
| JWT: login, token decodificado, sin token 401, escalado 403, token manipulado 401 | JWT: sin token 401, lector en ruta de bibliotecario 403, token vencido 401, `alg: none` 401 |
