#!/usr/bin/env bash
# Utilidades comunes de las pruebas automáticas (se cargan con: source pruebas/lib.sh)
# Cada "verificar" compara lo esperado con lo obtenido y lo marca ✔ o ✘; al final "resumen" da el total.

API=http://localhost:8080          # portal (nginx): el mismo camino que usa el navegador
MAILPIT=http://localhost:8025
P="docker compose -p rediseno"
CLAVE=Clave2026
LUIS=luis.paz@gmail.com;  LUIS_COD=2020000003; LUIS_DNI=70000003   # docente (lector)
ROSA=rosa.vela@gmail.com                                            # bibliotecaria
ANA=ana.rios@gmail.com                                              # alumna
ISBN5=9780137081073   # libro 5: The Clean Coder (3 ejemplares)
ISBN8=9780134757599   # libro 8: Refactoring (2 ejemplares)

PASARON=0; FALLARON=0; FALLOS=(); CREADOS=()

R=$'\033[0m'; NEG=$'\033[1m'; CIAN=$'\033[1;36m'; AMA=$'\033[0;33m'; VERDE=$'\033[1;32m'; ROJO=$'\033[1;31m'; GRIS=$'\033[0;90m'

titulo() { printf '\n%s╔══════════════════════════════════════════════════════════════════════╗\n║ %-68s ║\n╚══════════════════════════════════════════════════════════════════════╝%s\n' "$CIAN" "$*" "$R"; }
paso()   { printf '\n%s── %s%s\n' "$CIAN" "$*" "$R"; }
nota()   { printf '%s   %s%s\n' "$AMA" "$*" "$R"; }
campo()  { sed -n 's/.*"'"$1"'":"\{0,1\}\([^",}]*\).*/\1/p' | head -1; }

# verificar "qué se comprueba" ESPERADO OBTENIDO
verificar() {
  if [ "$2" = "$3" ]; then
    PASARON=$((PASARON + 1)); printf '   %s✔%s %s %s(%s)%s\n' "$VERDE" "$R" "$1" "$GRIS" "$3" "$R"
  else
    FALLARON=$((FALLARON + 1)); FALLOS+=("$1: se esperaba '$2' y se obtuvo '$3'")
    printf '   %s✘ %s: se esperaba «%s» y se obtuvo «%s»%s\n' "$ROJO" "$1" "$2" "$3" "$R"
  fi
}
# verificar_contiene "qué" TEXTO_ESPERADO (busca en la última respuesta)
verificar_contiene() {
  if echo "$RESP" | grep -qF -- "$2"; then verificar "$1" "contiene $2" "contiene $2"
  else verificar "$1" "contiene $2" "no lo contiene"; fi
}

# verificar_caido "qué": el proxy responde 502 (sin servicio) o 504 (no respondió a tiempo); el portal muestra
# en ambos casos "Servicio no disponible"
verificar_caido() {
  case "$CODIGO" in 502|504) PASARON=$((PASARON + 1)); printf '   %s✔%s %s %s(%s)%s\n' "$VERDE" "$R" "$1" "$GRIS" "$CODIGO" "$R" ;; *) verificar "$1" "502/504" "$CODIGO" ;; esac
}

# llamar METODO RUTA TOKEN [CUERPO] -> deja CODIGO y RESP
llamar() {
  local metodo=$1 ruta=$2 token=$3 cuerpo=${4:-} tmp
  tmp=$(mktemp)
  printf '%s → %s %s%s %s\n' "$NEG" "$metodo" "$ruta" "$R" "$cuerpo"
  local args=(-s -o "$tmp" -w '%{http_code}' --max-time 20 -X "$metodo" "$API$ruta")
  [ -n "$token" ] && args+=(-H "Authorization: Bearer $token")
  [ -n "$cuerpo" ] && args+=(-H 'Content-Type: application/json' --data "$cuerpo")
  CODIGO=$(curl "${args[@]}")
  RESP=$(tr -d '\r' < "$tmp"); rm -f "$tmp"
  printf '%s ← HTTP %s%s %s\n' "$NEG" "$CODIGO" "$R" "$(echo "$RESP" | tr '\n' ' ' | cut -c1-200)"
}

sql() {   # sql libros|prestamos|usuarios|notificaciones "consulta" (tabla)
  docker exec rediseno-db-$1-1 sh -c "mysql -uroot -p\"\$MYSQL_ROOT_PASSWORD\" bd_$1 -t -e \"$2\"" 2>/dev/null
}
dato() {  # dato libros|prestamos "consulta" -> un solo valor
  docker exec rediseno-db-$1-1 sh -c "mysql -uroot -p\"\$MYSQL_ROOT_PASSWORD\" bd_$1 -N -B -e \"$2\"" 2>/dev/null | tr -d '\r'
}

ver_libro() {   # cómo ve el libro cada microservicio, cada uno en su propia BD
  nota "ms-libros (catálogo):"
  sql libros "SELECT LibCodigo, LibTitulo, LibUbicacion, LibStockTotal AS total, LibEnUso AS en_uso, LibStockDisponible AS disponibles, LibEstado AS activo FROM Libro WHERE LibCodigo=$1" | sed 's/^/   /'
  nota "ms-prestamos (copia local + sus préstamos en curso):"
  sql prestamos "SELECT c.LibCodigo, c.LibTitulo, c.LibUbicacion, c.LibStockTotal AS total, c.LibEstado AS activo, (SELECT COUNT(*) FROM Prestamo p WHERE p.LibCodigo=c.LibCodigo AND p.PreEstado IN ('SOLICITADO','ACTIVO')) AS en_uso FROM LibroCopia c WHERE c.LibCodigo=$1" | sed 's/^/   /'
}
en_uso_libros()    { dato libros "SELECT LibEnUso FROM Libro WHERE LibCodigo=$1"; }
en_uso_prestamos() { dato prestamos "SELECT COUNT(*) FROM Prestamo WHERE LibCodigo=$1 AND PreEstado IN ('SOLICITADO','ACTIVO')"; }

mensajes_en_cola() {
  docker exec rediseno-rabbitmq-1 rabbitmqctl list_queues -q name messages 2>/dev/null | tr -d '\r' | awk -v c="$1" '$1==c {print $2}'
}
ver_colas() {
  docker exec rediseno-rabbitmq-1 rabbitmqctl list_queues -q name messages consumers 2>/dev/null | tr -d '\r' \
    | grep -v dlq | awk '{printf "   cola %-24s mensajes %-3s consumidores %s\n", $1, $2, $3}'
}

correos_con() {   # cuántos correos de Mailpit tienen este asunto exacto
  curl -s "$MAILPIT/api/v1/messages?limit=200" | grep -o '"Subject":"[^"]*"' | grep -cF "\"Subject\":\"$1\""
}

login() {
  curl -s --max-time 20 -X POST "$API/api/auth/login" -H 'Content-Type: application/json' \
       --data "{\"correo\":\"$1\",\"password\":\"$CLAVE\"}" | campo token
}

esperar() { printf '%s   (esperando %ss a que llegue el evento por RabbitMQ...)%s\n' "$GRIS" "$1" "$R"; sleep "$1"; }

# esperar_que "descripción" SEGUNDOS comando...: repite el comando cada segundo hasta que tenga éxito
esperar_que() {
  local desc=$1 max=$2; shift 2
  printf '%s   esperando: %s (máx. %ss)%s' "$GRIS" "$desc" "$max" "$R"
  for ((i = 0; i < max; i++)); do
    if "$@" >/dev/null 2>&1; then printf '%s ... listo en %ss%s\n' "$GRIS" "$i" "$R"; return 0; fi
    sleep 1; printf '%s.%s' "$GRIS" "$R"
  done
  printf '%s ... no ocurrió%s\n' "$ROJO" "$R"; return 1
}

apagar()   { nota "docker compose stop $1"; $P stop "$1" 2>&1 | grep -v "^\s*$" | sed 's/^/   /'; }
encender() {
  local desde; desde=$(date -u +%Y-%m-%dT%H:%M:%SZ)
  nota "docker compose start $1"; $P start "$1" 2>&1 | grep -E "Started|Error" | sed 's/^/   /'
  ARRANQUE_DESDE=$desde; ARRANQUE_DE=$1
  esperar_que "$1 arrancado" 120 ya_arranco
}

ya_arranco() { docker logs --since "$ARRANQUE_DESDE" "rediseno-$ARRANQUE_DE-1" 2>&1 | grep -q 'Started Ms'; }

limpiar_creados() {
  [ ${#CREADOS[@]} -eq 0 ] && return
  local ids; ids=$(IFS=,; echo "${CREADOS[*]}")
  dato prestamos "DELETE FROM Prestamo WHERE PreCodigo IN ($ids) AND PreEstado NOT IN ('SOLICITADO','ACTIVO')" >/dev/null
  nota "Préstamos de prueba borrados: $ids (ya estaban cancelados o devueltos)"
}

resumen() {
  local total=$((PASARON + FALLARON))
  printf '\n%s══════════════════════════════ RESUMEN ═══════════════════════════════%s\n' "$CIAN" "$R"
  if [ "$FALLARON" -eq 0 ]; then
    printf '%s   ✔ %d de %d verificaciones correctas%s\n' "$VERDE" "$PASARON" "$total" "$R"
  else
    printf '%s   ✘ %d de %d verificaciones fallaron:%s\n' "$ROJO" "$FALLARON" "$total" "$R"
    for f in "${FALLOS[@]}"; do printf '%s     - %s%s\n' "$ROJO" "$f" "$R"; done
  fi
  [ "$FALLARON" -eq 0 ]
}

requisitos() {
  for s in ms-usuarios ms-libros ms-prestamos ms-notificaciones portal rabbitmq mailpit; do
    if ! docker ps --format '{{.Names}}' | grep -q "^rediseno-$s-1$"; then
      echo "${ROJO}Falta el contenedor rediseno-$s-1. Levanta el sistema: docker compose -p rediseno up -d${R}"; exit 1
    fi
  done
  TL=$(login $LUIS); TR=$(login $ROSA); TA=$(login $ANA)
  if [ -z "$TL" ] || [ -z "$TR" ] || [ -z "$TA" ]; then echo "${ROJO}No se pudo iniciar sesión (¿ms-usuarios arrancando?)${R}"; exit 1; fi
  nota "Sesión iniciada: Luis (docente), Ana (alumna) y Rosa (bibliotecaria)"
}
