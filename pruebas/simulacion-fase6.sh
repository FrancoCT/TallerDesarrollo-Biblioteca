#!/usr/bin/env bash
# Fase 6: se APAGA cada microservicio, uno por uno, y se comprueba que los demás siguen funcionando.
# Antes del rediseño, apagar ms-usuarios o ms-libros dejaba sin préstamos a todo el sistema.
# Uso (Git Bash, desde la carpeta Biblioteca): bash pruebas/simulacion-fase6.sh
cd "$(dirname "$0")/.." || exit 1
source pruebas/lib.sh

titulo "FASE 6 · Prueba de apagado de cada microservicio"
requisitos
nota "Los tokens se obtienen ahora; cada servicio los valida solo, con la clave compartida."

# ─────────────────────────────────────────────────────────────────────────────
titulo "A · ms-usuarios APAGADO"
apagar ms-usuarios

paso "Iniciar sesión es lo único que necesita a ms-usuarios"
llamar POST /api/auth/login "" "{\"correo\":\"$ANA\",\"password\":\"$CLAVE\"}"
verificar_caido "login sin ms-usuarios no responde (el portal muestra 'Servicio no disponible')"

paso "Con su sesión abierta, Luis busca y solicita un libro"
llamar GET "/api/libros?q=Clean" "$TL"
verificar "catálogo (ms-libros)" 200 "$CODIGO"
llamar POST /api/prestamos "$TL" "{\"isbn\":\"$ISBN5\"}"
verificar "solicitar (ms-prestamos usa su copia del lector)" 201 "$CODIGO"
ID_A=$(echo "$RESP" | campo preCodigo); CR_A=$(echo "$RESP" | campo codigoRecojo); CREADOS+=("$ID_A")

paso "Rosa atiende en el mostrador: busca a Luis por su código universitario"
llamar GET /api/prestamos/lector/$LUIS_COD "$TR"
verificar "mostrador sin ms-usuarios (antes fallaba)" 200 "$CODIGO"
verificar_contiene "trae los datos de Luis desde la copia local" '"nombres":"Luis"'
verificar_contiene "y su situación" '"solicitudesPendientes":1'

paso "Rosa entrega con el código de recojo y el DNI, y luego recibe la devolución"
llamar GET /api/prestamos/recojo/$CR_A "$TR"
verificar "buscar el código $CR_A" 200 "$CODIGO"
llamar POST /api/prestamos/$ID_A/entrega "$TR" "{\"documento\":\"$LUIS_DNI\"}"
verificar "entrega" 200 "$CODIGO"
verificar "estado" ACTIVO "$(echo "$RESP" | campo estado)"
llamar GET /api/prestamos/vencidos "$TR"
verificar "lista de vencidos" 200 "$CODIGO"
llamar PUT /api/prestamos/$ID_A/devolucion "$TR"
verificar "devolución" 200 "$CODIGO"
verificar "estado" DEVUELTO "$(echo "$RESP" | campo estado)"

encender ms-usuarios
llamar POST /api/auth/login "" "{\"correo\":\"$ANA\",\"password\":\"$CLAVE\"}"
verificar "al volver, el login funciona" 200 "$CODIGO"

# ─────────────────────────────────────────────────────────────────────────────
titulo "B · ms-libros APAGADO"
apagar ms-libros

paso "El catálogo no responde, pero los préstamos sí"
llamar GET "/api/libros?q=Clean" "$TL"
verificar_caido "catálogo sin ms-libros no responde"
llamar POST /api/prestamos "$TL" "{\"isbn\":\"$ISBN5\"}"
verificar "solicitar (ms-prestamos usa su copia del libro)" 201 "$CODIGO"
ID_B=$(echo "$RESP" | campo preCodigo); CREADOS+=("$ID_B")
llamar GET /api/prestamos/usuario/3 "$TL"
verificar "Mis préstamos" 200 "$CODIGO"
verificar_contiene "con el título del libro (copia local)" '"titulo":"The Clean Coder"'
llamar GET "/api/prestamos/reportes/mas-prestados?desde=2026-01-01&hasta=2026-12-31" "$TR"
verificar "reporte de más prestados" 200 "$CODIGO"
sleep 2
ver_colas
verificar "el aviso para ms-libros espera en su cola" 1 "$(mensajes_en_cola libros.ejemplares.q)"

encender ms-libros
cola_vacia() { [ "$(mensajes_en_cola libros.ejemplares.q)" = 0 ]; }
esperar_que "cola de ms-libros vacía" 30 cola_vacia
ver_libro 5
verificar "ms-libros se puso al día: en uso igual que en ms-prestamos" "$(en_uso_prestamos 5)" "$(en_uso_libros 5)"
llamar PATCH /api/prestamos/$ID_B/cancelar "$TL"
verificar "Luis cancela su solicitud" 204 "$CODIGO"

# ─────────────────────────────────────────────────────────────────────────────
titulo "C · ms-prestamos APAGADO"
apagar ms-prestamos

paso "Solicitar no está disponible, pero el resto del sistema sí"
llamar POST /api/prestamos "$TL" "{\"isbn\":\"$ISBN5\"}"
verificar_caido "solicitar sin ms-prestamos no responde"
llamar GET "/api/libros?q=Clean" "$TA"
verificar "catálogo" 200 "$CODIGO"
llamar POST /api/auth/login "" "{\"correo\":\"$ANA\",\"password\":\"$CLAVE\"}"
verificar "login" 200 "$CODIGO"

paso "Rosa cambia la ubicación del libro 5 mientras ms-prestamos está apagado"
CUERPO5='{"isbn":"'$ISBN5'","titulo":"The Clean Coder","autor":"Robert C. Martin","editorial":"Prentice Hall","anio":2011,"catCodigo":1,"stockTotal":3,"ubicacion":"EST-09-Z"}'
llamar PUT /api/libros/5 "$TR" "$CUERPO5"
verificar "editar libro (ms-libros)" 200 "$CODIGO"
sleep 2
ver_colas
verificar "el cambio espera en la cola de ms-prestamos" 1 "$(mensajes_en_cola prestamos.libros.q)"

encender ms-prestamos
copia_actualizada() { [ "$(dato prestamos 'SELECT LibUbicacion FROM LibroCopia WHERE LibCodigo=5')" = EST-09-Z ]; }
esperar_que "copia de ms-prestamos actualizada" 30 copia_actualizada
ver_libro 5
verificar "la copia local recibió la nueva ubicación" EST-09-Z "$(dato prestamos 'SELECT LibUbicacion FROM LibroCopia WHERE LibCodigo=5')"
llamar POST /api/prestamos "$TL" "{\"isbn\":\"$ISBN5\"}"
verificar "solicitar vuelve a funcionar" 201 "$CODIGO"
verificar "y el lector ve la ubicación nueva" EST-09-Z "$(echo "$RESP" | campo ubicacion)"
ID_C=$(echo "$RESP" | campo preCodigo); CREADOS+=("$ID_C")
llamar PATCH /api/prestamos/$ID_C/cancelar "$TL"
verificar "cancelar" 204 "$CODIGO"
llamar PUT /api/libros/5 "$TR" "${CUERPO5/EST-09-Z/EST-03-A}"
verificar "se restaura la ubicación EST-03-A" 200 "$CODIGO"

# ─────────────────────────────────────────────────────────────────────────────
titulo "D · ms-notificaciones APAGADO"
apagar ms-notificaciones

paso "Luis solicita: el préstamo no espera al correo"
llamar POST /api/prestamos "$TL" "{\"isbn\":\"$ISBN8\"}"
verificar "solicitar sin ms-notificaciones" 201 "$CODIGO"
ID_D=$(echo "$RESP" | campo preCodigo); CR_D=$(echo "$RESP" | campo codigoRecojo); CREADOS+=("$ID_D")
ASUNTO="Solicitud $CR_D registrada"
ANTES=$(correos_con "$ASUNTO")
sleep 4
ver_colas
verificar "el correo no se envió todavía" "$ANTES" "$(correos_con "$ASUNTO")"
verificar "el evento espera en la cola de notificaciones" 1 "$(mensajes_en_cola notificaciones.q)"

encender ms-notificaciones
correo_llego() { [ "$(correos_con "$ASUNTO")" -gt "$ANTES" ]; }
esperar_que "llegue el correo «$ASUNTO» a Mailpit" 60 correo_llego
verificar "el correo llegó al encender ms-notificaciones" "$((ANTES + 1))" "$(correos_con "$ASUNTO")"
llamar PATCH /api/prestamos/$ID_D/cancelar "$TL"
verificar "Luis cancela su solicitud" 204 "$CODIGO"

# ─────────────────────────────────────────────────────────────────────────────
titulo "Final · todo encendido y consistente"
sleep 3
for libro in 5 8; do
  verificar "libro $libro: ms-libros y ms-prestamos coinciden en ejemplares en uso" "$(en_uso_prestamos $libro)" "$(en_uso_libros $libro)"
done
limpiar_creados
resumen
