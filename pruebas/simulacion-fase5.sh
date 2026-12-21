#!/usr/bin/env bash
# Simulación de la fase 5: ms-prestamos ya NO llama a ms-libros.
#   - ms-prestamos guarda una copia de los libros (LibroCopia) que llega por eventos libro.*
#   - ms-prestamos cuenta los ejemplares en uso y avisa con ejemplares.actualizados
#   - ms-libros recalcula los "disponibles" del catálogo con ese aviso
#
# Requisitos: el stack levantado (docker compose -p rediseno up -d), curl y docker.
# Uso (Git Bash, desde la carpeta Biblioteca):  bash pruebas/simulacion-fase5.sh
# Deja la BD como estaba: borra los préstamos que crea y restaura los libros que edita.

set -u
API=http://localhost:8080
P="docker compose -p rediseno"
LUIS=luis.paz@gmail.com      # docente (lector)
ROSA=rosa.vela@gmail.com     # bibliotecaria
CLAVE=Clave2026
ISBN5=9780137081073          # libro 5: The Clean Coder (3 ejemplares)
ISBN8=9780134757599          # libro 8: Refactoring (2 ejemplares)
CREADOS=()

# ---------- utilidades ----------
paso()  { printf '\n\033[1;36m══ %s ══\033[0m\n' "$*"; }
nota()  { printf '\033[0;33m   %s\033[0m\n' "$*"; }
campo() { sed -n 's/.*"'"$1"'":"\{0,1\}\([^",}]*\).*/\1/p' | head -1; }

# llamar METODO RUTA TOKEN [CUERPO]: muestra la petición y la respuesta
llamar() {
  local metodo=$1 ruta=$2 token=$3 cuerpo=${4:-}
  printf '\033[1m → %s %s\033[0m %s\n' "$metodo" "$ruta" "$cuerpo"
  local args=(-s -o /tmp/resp.$$ -w '%{http_code}' -X "$metodo" "$API$ruta")
  [ -n "$token" ] && args+=(-H "Authorization: Bearer $token")
  [ -n "$cuerpo" ] && args+=(-H 'Content-Type: application/json' --data "$cuerpo")
  CODIGO=$(curl "${args[@]}")
  RESP=$(cat /tmp/resp.$$ 2>/dev/null); rm -f /tmp/resp.$$
  printf '\033[1m ← HTTP %s\033[0m %s\n' "$CODIGO" "$(echo "$RESP" | cut -c1-260)"
}

sql() {   # sql libros|prestamos "consulta"
  docker exec rediseno-db-$1-1 sh -c "mysql -uroot -p\"\$MYSQL_ROOT_PASSWORD\" bd_$1 -t -e \"$2\"" 2>/dev/null
}

ver_libro() {   # cómo ve el libro cada microservicio
  nota "ms-libros (catálogo, su propia BD):"
  sql libros "SELECT LibCodigo, LibTitulo, LibUbicacion, LibStockTotal AS total, LibEnUso AS en_uso, LibStockDisponible AS disponibles, LibEstado AS activo FROM Libro WHERE LibCodigo=$1"
  nota "ms-prestamos (copia local + sus préstamos en curso, su propia BD):"
  sql prestamos "SELECT c.LibCodigo, c.LibTitulo, c.LibUbicacion, c.LibStockTotal AS total, c.LibEstado AS activo, (SELECT COUNT(*) FROM Prestamo p WHERE p.LibCodigo=c.LibCodigo AND p.PreEstado IN ('SOLICITADO','ACTIVO')) AS en_uso FROM LibroCopia c WHERE c.LibCodigo=$1"
}

cola() {
  docker exec rediseno-rabbitmq-1 rabbitmqctl list_queues name messages 2>/dev/null | grep -E "libros.ejemplares.q|prestamos.libros.q" | sed 's/^/   cola /'
}

esperar() { nota "(esperando ${1}s a que llegue el evento por RabbitMQ...)"; sleep "$1"; }

login() {
  curl -s -X POST "$API/api/auth/login" -H 'Content-Type: application/json' \
       --data "{\"correo\":\"$1\",\"password\":\"$CLAVE\"}" | campo token
}

# ---------- 0. inicio ----------
paso "0. Inicio de sesión"
TL=$(login $LUIS); TR=$(login $ROSA)
[ -z "$TL" ] || [ -z "$TR" ] && { echo "No se pudo iniciar sesión: ¿está levantado el stack?"; exit 1; }
nota "Luis (docente) y Rosa (bibliotecaria) tienen token"

paso "1. Estado inicial del libro 5 en los dos microservicios"
ver_libro 5

paso "2. Luis solicita el libro 5 (ms-prestamos decide solo, con su copia local)"
llamar POST /api/prestamos "$TL" "{\"isbn\":\"$ISBN5\"}"
ID1=$(echo "$RESP" | campo preCodigo); CREADOS+=("$ID1")
esperar 3
ver_libro 5
nota "Log de ms-libros al recibir ejemplares.actualizados:"
docker logs rediseno-ms-libros-1 2>&1 | grep "Libro 5:" | tail -1 | sed 's/^/   /'

paso "3. Luis cancela: el ejemplar vuelve a estar disponible en el catálogo"
llamar PATCH /api/prestamos/$ID1/cancelar "$TL"
esperar 3
ver_libro 5

paso "4. Se APAGA ms-libros y Luis igual puede solicitar"
$P stop ms-libros 2>&1 | sed 's/^/   /'
llamar GET /api/libros/5 "$TL"
nota "El catálogo no responde (ms-libros apagado), pero solicitar NO depende de él:"
llamar POST /api/prestamos "$TL" "{\"isbn\":\"$ISBN5\"}"
ID2=$(echo "$RESP" | campo preCodigo); CR2=$(echo "$RESP" | campo codigoRecojo); CREADOS+=("$ID2")
sleep 2
nota "El aviso para ms-libros espera en SU cola de RabbitMQ:"
cola

paso "5. Se ENCIENDE ms-libros: procesa lo pendiente y se pone al día solo"
$P start ms-libros 2>&1 | sed 's/^/   /'
for i in $(seq 1 60); do
  [ "$(curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $TL" $API/api/libros/5)" = 200 ] && break; sleep 2
done
sleep 3
llamar GET /api/libros/5 "$TL"
cola
ver_libro 5
nota "Al arrancar, ms-libros vuelve a publicar todo el catálogo (corrige la copia si se perdió algún evento):"
docker logs rediseno-ms-libros-1 2>&1 | grep "Sincronización inicial" | tail -1 | sed 's/^/   /'

paso "6. Rosa entrega el libro en el mostrador (código $CR2, DNI de Luis) y luego lo recibe de vuelta"
llamar GET /api/prestamos/recojo/$CR2 "$TR"
llamar POST /api/prestamos/$ID2/entrega "$TR" '{"documento":"70000003"}'
esperar 2
ver_libro 5
llamar PUT /api/prestamos/$ID2/devolucion "$TR"
esperar 3
ver_libro 5

paso "7. Rosa cambia la ubicación del libro 5 en ms-libros: la copia de ms-prestamos se actualiza sola"
CUERPO5='{"isbn":"'$ISBN5'","titulo":"The Clean Coder","autor":"Robert C. Martin","editorial":"Prentice Hall","anio":2011,"catCodigo":1,"stockTotal":3,"ubicacion":"EST-09-Z"}'
llamar PUT /api/libros/5 "$TR" "$CUERPO5"
esperar 3
ver_libro 5
nota "Se restaura la ubicación original:"
llamar PUT /api/libros/5 "$TR" "${CUERPO5/EST-09-Z/EST-03-A}"

paso "8. Rosa da de baja el libro 8: ms-prestamos lo sabe sin preguntarle a nadie"
llamar PATCH /api/libros/8/estado "$TR" '{"activo":false}'
esperar 3
ver_libro 8
llamar POST /api/prestamos "$TL" "{\"isbn\":\"$ISBN8\"}"
nota "Se reactiva:"
llamar PATCH /api/libros/8/estado "$TR" '{"activo":true}'

paso "9. RN08 en ms-libros usa los ejemplares en uso que informa ms-prestamos"
nota "El libro 1 tiene 2 ejemplares en uso; reducir su total a 1 no se permite:"
llamar PUT /api/libros/1 "$TR" '{"isbn":"9786071503145","titulo":"Ingenier\u00eda del software","autor":"Roger S. Pressman","editorial":"McGraw-Hill","anio":2010,"catCodigo":1,"stockTotal":1,"ubicacion":"EST-01-A"}'

paso "10. El endpoint antiguo PATCH /api/libros/{id}/stock ya no existe"
llamar PATCH /api/libros/5/stock "$TR" '{"operacion":"DESCONTAR"}'

paso "11. Correos que generaron los eventos (Mailpit, http://localhost:8025)"
curl -s "http://localhost:8025/api/v1/messages?limit=4" | grep -o '"Subject":"[^"]*"' | sed 's/^/   /'

paso "12. Limpieza: se borran los préstamos de esta simulación"
IDS=$(IFS=,; echo "${CREADOS[*]}")
sql prestamos "DELETE FROM Prestamo WHERE PreCodigo IN ($IDS)"
nota "Préstamos $IDS borrados (ya estaban cancelados o devueltos: el conteo en uso no cambia)"
ver_libro 5
