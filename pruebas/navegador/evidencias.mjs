// Evidencias (capturas PNG) de Kafka actividades 5 y 6 y del API Gateway, por separado para ms-usuarios y ms-prestamos.
// Ventana izquierda: el portal (Rosa y Luis generan eventos reales). Ventana derecha: Kafka UI, las respuestas
// reales del gateway y el código. Cada captura se guarda en evidencias/<servicio>/ con su descripción en evidencias.json.
// Requisitos: sistema levantado (docker compose -p rediseno up -d) con kafka, kafka-ui y api-gateway; Chrome.
// Uso: doble clic en pruebas/TOMAR-EVIDENCIAS.bat   (o: cd pruebas/navegador && node evidencias.mjs)
import { chromium } from 'playwright-core';
import { spawnSync } from 'node:child_process';
import { mkdirSync, readFileSync, readdirSync, writeFileSync, rmSync } from 'node:fs';
import { createRequire } from 'node:module';
import { createHmac } from 'node:crypto';
import path from 'node:path';
import hljs from 'highlight.js';

const RAIZ = path.resolve(import.meta.dirname, '..', '..');
const PORTAL = 'http://localhost:8080';
const GATEWAY = 'http://localhost:8000';
const KAFKA_UI = 'http://localhost:8090/ui/clusters/biblioteca/all-topics';
const CLAVE = 'clave2026';
const INVISIBLE = process.env.HEADLESS === '1';
const LENTO = Number(process.env.LENTO ?? (INVISIBLE ? 0.1 : 1));
const pausa = (ms) => new Promise((r) => setTimeout(r, ms * LENTO));
const espera = (ms) => new Promise((r) => setTimeout(r, ms));   // tiempo real (no se acelera)
const log = (t) => console.log(`[${new Date().toLocaleTimeString()}] ${t}`);
const CSS_CODIGO = readFileSync(createRequire(import.meta.url).resolve('highlight.js/styles/vs2015.css'), 'utf8');

// ---------- Docker, Kafka y BD ----------
function comando(args) {   // devuelve la salida real (stdout + stderr) para mostrarla en la captura
  const r = spawnSync('docker', args, { encoding: 'utf8' });
  return `${r.stdout ?? ''}${r.stderr ?? ''}`.trim();
}
const KAFKA_BIN = (h) => ['exec', 'rediseno-kafka-1', `/opt/kafka/bin/${h}`, '--bootstrap-server', 'localhost:9092'];
function offsets(topic, tiempo) {   // -2 = primer offset que aún existe, -1 = siguiente offset a escribir
  return comando([...KAFKA_BIN('kafka-get-offsets.sh'), '--topic', topic, '--time', String(tiempo)])
    .split('\n').reduce((s, l) => s + Number(l.split(':')[2] || 0), 0);
}
const guardados = (t) => offsets(t, -1) - offsets(t, -2);
function leerTopic(topic) {   // como en el PDF: kafka-console-consumer --from-beginning
  return comando([...KAFKA_BIN('kafka-console-consumer.sh'), '--topic', topic, '--from-beginning',
    '--property', 'print.key=true', '--property', 'print.offset=true', '--timeout-ms', '5000'])
    .split('\n').filter((l) => l.startsWith('Offset:'));
}
// Para la captura: offset, clave y los campos que importan del valor (el JSON completo no cabe en una línea)
const CAMPOS = ['tipo', 'usuCodigo', 'activo', 'libCodigo', 'enUso', 'fecha'];
function lineaCorta(l) {
  const [offset, clave, valor] = l.split('\t');
  try {
    const v = JSON.parse(valor);
    return `${offset}\t${clave}\t${JSON.stringify(Object.fromEntries(CAMPOS.filter((c) => c in v).map((c) => [c, v[c]])))}`;
  } catch { return l; }
}
const valoresDe = (topic, clave) => leerTopic(topic).filter((l) => l.split('\t')[1] === clave).length;
const sql = (bd, c) => comando(['exec', `rediseno-db-${bd}-1`, 'sh', '-c', `mysql -uroot -p"$MYSQL_ROOT_PASSWORD" bd_${bd} -N -B -e "${c}" 2>/dev/null`]);

// ---------- ventanas y narración ----------
async function abrirVentana(quien, color, x, ancho) {
  const navegador = await chromium.launch({
    channel: 'chrome', headless: INVISIBLE, slowMo: 100 * LENTO,
    args: [`--window-position=${x},0`, `--window-size=${ancho},1040`, '--no-first-run', '--no-default-browser-check'],
  });
  const contexto = await navegador.newContext({ viewport: INVISIBLE ? { width: ancho, height: 900 } : null, locale: 'es-PE' });
  await contexto.addInitScript(({ quien, color }) => {
    const pintar = () => {
      if (!document.body) return;
      let b = document.getElementById('__sim');
      if (!b) {
        b = document.createElement('div');
        b.id = '__sim';
        Object.assign(b.style, {
          position: 'fixed', left: '0', right: '0', bottom: '0', zIndex: '2147483647', pointerEvents: 'none',
          background: 'rgba(17,24,39,.94)', color: '#fff', font: '600 16px/1.35 system-ui, sans-serif',
          padding: '10px 14px', display: 'flex', gap: '12px', alignItems: 'center',
        });
        document.body.appendChild(b);
      }
      const html = `<span style="background:${color};padding:4px 10px;border-radius:8px;white-space:nowrap">${quien}</span>`
        + `<span style="flex:1">${sessionStorage.getItem('__narracion') || ''}</span>`;
      if (b.innerHTML !== html) b.innerHTML = html;
    };
    window.__pintar = pintar;
    document.addEventListener('DOMContentLoaded', pintar);
    setInterval(pintar, 400);
  }, { quien, color });
  return { navegador, contexto };
}
async function narrar(p, texto) {
  log(texto.replace(/<[^>]+>/g, ''));
  await p.evaluate((t) => { sessionStorage.setItem('__narracion', t); window.__pintar?.(); }, texto).catch(() => {});
  await pausa(1200);
}
async function clic(loc) {
  await loc.waitFor({ state: 'visible', timeout: 30000 });
  await loc.scrollIntoViewIfNeeded();
  const el = await loc.elementHandle();
  await el.evaluate((e) => { e.style.outline = '4px solid #f59e0b'; e.style.outlineOffset = '3px'; });
  await pausa(500);
  await loc.click();
  await el.evaluate((e) => { e.style.outline = ''; }).catch(() => {});
  await el.dispose();
}
async function escribir(loc, texto) {
  await loc.waitFor({ state: 'visible', timeout: 30000 });
  await loc.click();
  await loc.fill('');
  await loc.pressSequentially(texto, { delay: 50 * LENTO });
}
async function ingresar(p, correo) {
  await p.goto(`${PORTAL}/ingresar`);
  await escribir(p.getByLabel('Correo', { exact: true }), correo);
  await escribir(p.getByLabel('Contraseña', { exact: true }), 'Clave2026');
  await clic(p.getByRole('button', { name: 'Ingresar', exact: true }));
  await p.waitForURL((u) => !u.pathname.startsWith('/ingresar'), { timeout: 30000 });
}
const ir = (p, enlace) => clic(p.getByRole('navigation', { name: 'Menú principal' }).getByRole('link', { name: enlace }));

// ---------- capturas ----------
const CARPETAS = { usuarios: 'ms-usuarios', prestamos: 'ms-prestamos' };
const manifiesto = { usuarios: [], prestamos: [] };
// SOLO=clave-prestamos: solo toma las 2 capturas de X-API-KEY en ms-prestamos y las añade a las que ya existen
const SOLO = process.env.SOLO;
for (const [k, c] of Object.entries(CARPETAS)) {
  const carpeta = path.join(RAIZ, 'evidencias', c);
  if (SOLO) {
    manifiesto[k] = JSON.parse(readFileSync(path.join(carpeta, 'evidencias.json'), 'utf8'))
      .filter((x) => !(SOLO === 'clave-prestamos' && k === 'prestamos' && /gw-prestamos-(sin|con)-clave/.test(x.archivo)));
    continue;
  }
  // Se vacía la carpeta sin borrarla: si está abierta en el Explorador, borrar la carpeta falla (EBUSY)
  mkdirSync(carpeta, { recursive: true });
  for (const f of readdirSync(carpeta)) if (!f.startsWith('~$')) rmSync(path.join(carpeta, f), { recursive: true, force: true });
}
function guardarManifiestos() {
  for (const [k, c] of Object.entries(CARPETAS)) {
    writeFileSync(path.join(RAIZ, 'evidencias', c, 'evidencias.json'), JSON.stringify(manifiesto[k], null, 2));
  }
}
// servicio: 'usuarios' | 'prestamos'; seccion: título de la sección del informe
async function foto(p, servicio, seccion, nombre, titulo, descripcion, elemento) {
  const lista = manifiesto[servicio];
  const archivo = `${String(lista.length + 1).padStart(2, '0')}-${nombre}.png`;
  const destino = path.join(RAIZ, 'evidencias', CARPETAS[servicio], archivo);
  await p.evaluate(() => {
    const b = document.getElementById('__sim'); if (b) b.style.visibility = 'hidden';
    document.querySelectorAll('*').forEach((e) => { if (e.scrollLeft) e.scrollLeft = 0; });   // tablas desplazadas al lado
  }).catch(() => {});
  await pausa(300);
  if (elemento) await p.locator(elemento).screenshot({ path: destino });
  else await p.screenshot({ path: destino });
  await p.evaluate(() => { const b = document.getElementById('__sim'); if (b) b.style.visibility = 'visible'; }).catch(() => {});
  lista.push({ archivo, seccion, titulo, descripcion, hora: new Date().toLocaleTimeString('es-PE') });
  guardarManifiestos();
  log(`  📷 ${CARPETAS[servicio]}/${archivo}`);
}

const esc = (s) => String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
const PLANTILLA = (cuerpo) => `<!doctype html><html><head><meta charset="utf-8"><style>
  body{margin:0;padding:24px;background:#e5e7eb;font-family:system-ui,sans-serif}
  #lienzo{display:inline-block;min-width:900px;max-width:1500px;border-radius:10px;overflow:hidden;box-shadow:0 8px 30px rgba(0,0,0,.25)}
  .barra{background:#323233;color:#ccc;font:13px/1 system-ui;padding:10px 14px;display:flex;gap:8px;align-items:center}
  .barra i{width:12px;height:12px;border-radius:50%;display:inline-block}
  pre{margin:0;padding:14px 18px;font:14px/1.5 Consolas,'Cascadia Mono',monospace;white-space:pre-wrap;word-break:break-all}
  .term pre{background:#0c0c0c;color:#d4d4d4} .cmd{color:#facc15} .ok{color:#4ade80;font-weight:700} .mal{color:#f87171;font-weight:700}
  .k{color:#7dd3fc} .s{color:#86efac} .n{color:#fca5a5} .gris{color:#9ca3af}
  table.cod{border-collapse:collapse;width:100%;background:#1e1e1e;font:14px/1.5 Consolas,'Cascadia Mono',monospace}
  table.cod td{padding:0 14px;vertical-align:top;white-space:pre-wrap} td.ln{color:#858585;text-align:right;user-select:none;width:1%;padding-right:10px}
  tr.marca{background:#3a3d41} tr.marca td.ln{color:#facc15}
  ${CSS_CODIGO}
</style></head><body>${cuerpo}</body></html>`;
const barra = (t) => `<div class="barra"><i style="background:#ff5f56"></i><i style="background:#ffbd2e"></i><i style="background:#27c93f"></i><span style="margin-left:8px">${esc(t)}</span></div>`;

// Código fuente resaltado (VS Code oscuro), con número de línea y líneas marcadas
async function mostrarCodigo(p, archivo, { desde, hasta, marcar = [] } = {}) {
  const lineas = readFileSync(path.join(RAIZ, archivo), 'utf8').replace(/\r/g, '').split('\n');
  let ini = 0, fin = lineas.length - 1;
  if (desde) ini = lineas.findIndex((l) => desde.test(l));
  if (hasta) fin = ini + lineas.slice(ini).findIndex((l) => hasta.test(l));
  while (fin > ini && lineas[fin].trim() === '') fin--;
  const lenguaje = { java: 'java', yml: 'yaml', properties: 'properties' }[archivo.split('.').pop()] ?? 'plaintext';
  const filas = lineas.slice(ini, fin + 1).map((l, i) => {
    const html = hljs.highlight(l || ' ', { language: lenguaje }).value;
    const m = marcar.some((r) => r.test(l)) ? ' class="marca"' : '';
    return `<tr${m}><td class="ln">${ini + i + 1}</td><td class="hljs" style="background:none">${html}</td></tr>`;
  }).join('');
  await p.setContent(PLANTILLA(`<div id="lienzo">${barra(archivo)}<table class="cod">${filas}</table></div>`));
  await pausa(1500);
}

// Consola: el comando (o la petición curl equivalente) y su resultado REAL
function jsonColor(v, sangria = '') {
  const s2 = sangria + '  ';
  if (Array.isArray(v)) return v.length ? `[\n${v.map((x) => s2 + jsonColor(x, s2)).join(',\n')}\n${sangria}]` : '[]';
  if (v && typeof v === 'object') {
    const e = Object.entries(v);
    return e.length ? `{\n${e.map(([k, x]) => `${s2}<span class="k">"${esc(k)}"</span>: ${jsonColor(x, s2)}`).join(',\n')}\n${sangria}}` : '{}';
  }
  if (typeof v === 'string') return `<span class="s">"${esc(v)}"</span>`;
  return `<span class="n">${esc(String(v))}</span>`;
}
function recortar(v) {   // listas largas: 2 elementos + aviso; textos largos (token): cortados
  if (Array.isArray(v)) return v.length > 2 ? [...v.slice(0, 2).map(recortar), `… ${v.length - 2} elemento(s) más`] : v.map(recortar);
  if (v && typeof v === 'object') return Object.fromEntries(Object.entries(v).map(([k, x]) => [k, recortar(x)]));
  if (typeof v === 'string' && v.length > 70) return `${v.slice(0, 40)}…(${v.length} caracteres)`;
  return v;
}
async function mostrarConsola(p, titulo, bloques) {   // bloques: [{ cmd, salida (html) }]
  const html = bloques.map((b) => `<span class="cmd">$ ${esc(b.cmd)}</span>\n${b.salida}`).join('\n\n');
  await p.setContent(PLANTILLA(`<div id="lienzo" class="term">${barra(titulo)}<pre>${html}</pre></div>`));
  await pausa(1500);
}
// Paso 3.1 del laboratorio: "usa curl". Cada petición se hace con curl de verdad y se muestra su respuesta
async function http(metodo, ruta, { cabeceras = {}, cuerpo } = {}) {
  const args = ['-s', '-i', '-X', metodo, GATEWAY + ruta];
  for (const [k, v] of Object.entries(cabeceras)) args.push('-H', `${k}: ${v}`);
  if (cuerpo) args.push('-H', 'Content-Type: application/json', '--data', JSON.stringify(cuerpo));
  const inicio = Date.now();
  const r = spawnSync('curl', args, { encoding: 'utf8' });
  const salida = (r.stdout || '').replace(/\r/g, '');
  const corte = salida.indexOf('\n\n');
  const cabecera = corte >= 0 ? salida.slice(0, corte) : salida;
  const texto = corte >= 0 ? salida.slice(corte + 2) : '';
  const m = cabecera.match(/^HTTP\/[\d.]+ (\d+) ?(.*)$/m);
  let json; try { json = JSON.parse(texto); } catch { json = texto; }
  return { estado: m ? Number(m[1]) : 0, textoEstado: m ? m[2] : (r.stderr || 'sin respuesta'), json, ms: Date.now() - inicio };
}
function comoCurl(metodo, ruta, { cabeceras = {}, cuerpo } = {}) {
  const h = Object.entries(cabeceras).map(([k, v]) => ` -H "${k}: ${k === 'Authorization' ? v.slice(0, 20) + '…' : v}"`).join('');
  return `curl -i -X ${metodo} ${GATEWAY}${ruta}${h}${cuerpo ? ` -H "Content-Type: application/json" -d '${JSON.stringify(cuerpo)}'` : ''}`;
}
const salidaHttp = (r) => `<span class="${r.estado < 300 ? 'ok' : 'mal'}">HTTP/1.1 ${r.estado} ${esc(r.textoEstado)}</span>  <span class="gris">(${r.ms} ms)</span>\n`
  + (typeof r.json === 'string' ? esc(r.json) : jsonColor(r.completo ? r.json : recortar(r.json)));
async function peticion(p, servicio, seccion, nombre, titulo, descripcion, metodo, ruta, opciones = {}) {
  const r = await http(metodo, ruta, opciones);
  if (opciones.transformar) { r.json = opciones.transformar(r.json); r.completo = true; }
  await mostrarConsola(p, `Petición real al API Gateway (puerto 8000) — ${titulo}`, [{ cmd: comoCurl(metodo, ruta, opciones), salida: salidaHttp(r) }]);
  await foto(p, servicio, seccion, nombre, titulo, descripcion, '#lienzo');
  return r;
}
// ---------- JWT (documento 12) ----------
const SECRETO_JWT = process.env.JWT_SECRETO ?? 'biblioteca-unu-2026-clave-secreta-compartida-hs256';
const b64 = (o) => Buffer.from(typeof o === 'string' ? o : JSON.stringify(o)).toString('base64url');
const decodificar = (parte) => JSON.parse(Buffer.from(parte, 'base64url').toString('utf8'));
function firmar(payload) {   // HS256 con la clave del entorno de pruebas: un token "real" pero con los claims que queramos
  const cuerpo = `${b64({ alg: 'HS256' })}.${b64(payload)}`;
  return `${cuerpo}.${createHmac('sha256', SECRETO_JWT).update(cuerpo).digest('base64url')}`;
}
function manipular(token, rol) {   // paso 4: cambia el payload sin conocer la clave; la firma queda la original
  const [h, p, f] = token.split('.');
  return `${h}.${b64({ ...decodificar(p), rol })}.${f}`;
}
const sinFirma = (payload) => `${b64({ alg: 'none', typ: 'JWT' })}.${b64(payload)}.`;
async function mostrarJwt(p, token, titulo) {   // como el depurador de jwt.io: codificado a la izquierda, decodificado a la derecha
  const [h, pl, f] = token.split('.');
  const payload = decodificar(pl);
  const fecha = (n) => new Date(n * 1000).toLocaleString('es-PE');
  const notas = ['iat', 'nbf', 'exp'].filter((k) => k in payload).map((k) => `<span class="gris">${k} = ${fecha(payload[k])}</span>`).join('\n');
  await p.setContent(PLANTILLA(`<div id="lienzo" class="term">${barra(titulo)}<div style="display:flex;background:#0c0c0c">
    <pre style="flex:1;border-right:1px solid #333"><span class="gris">Codificado (Header.Payload.Signature)</span>\n\n<span style="color:#fb7185">${esc(h)}</span>.<span style="color:#c084fc">${esc(pl)}</span>.<span style="color:#38bdf8">${esc(f) || '(sin firma)'}</span></pre>
    <pre style="flex:1"><span class="gris">HEADER</span>\n${jsonColor(decodificar(h))}\n\n<span class="gris">PAYLOAD (solo codificado, no cifrado)</span>\n${jsonColor(payload)}\n${notas}\n\n<span class="gris">SIGNATURE</span>\n<span style="color:#38bdf8">HMACSHA256(base64Url(header) + "." + base64Url(payload), clave)</span></pre>
  </div></div>`));
  await pausa(1500);
}
const salidaTexto = (t, max = 150) => esc(t.split('\n').map((l) => (l.length > max ? l.slice(0, max) + '…' : l)).join('\n'));

// ---------- acciones en el portal ----------
async function cambiarEstado(p, nombre, accion) {   // accion: 'Activar' | 'Desactivar'
  await clic(p.getByRole('button', { name: new RegExp(`^${accion} a ${nombre}`) }));
  await clic(p.getByRole('button', { name: accion, exact: true }));
  const siguiente = accion === 'Activar' ? 'Desactivar' : 'Activar';
  await p.getByRole('button', { name: new RegExp(`^${siguiente} a ${nombre}`) }).waitFor({ timeout: 30000 });
}
async function buscarUsuario(p, texto) {
  await escribir(p.getByLabel('Buscar usuario'), texto);
  await clic(p.locator('form[role="search"]').getByRole('button', { name: 'Buscar' }));
}
async function solicitarYCancelar(p, titulo, busqueda) {
  await ir(p, 'Catálogo');
  await escribir(p.getByLabel('Buscar en el catálogo'), busqueda);
  await clic(p.getByRole('button', { name: 'Buscar', exact: true }));
  await clic(p.getByRole('button', { name: `Solicitar ${titulo}` }));
  await pausa(600);
  await clic(p.getByRole('button', { name: 'Confirmar solicitud' }));
  const alerta = p.getByText(/Código de recojo R-\d{6}/);
  await alerta.waitFor({ timeout: 30000 });
  const codigo = (await alerta.textContent()).match(/R-\d{6}/)[0];
  await clic(p.getByRole('link', { name: 'Ver mis préstamos' }));
  await clic(p.getByRole('tab', { name: /Por recoger/ }));
  await clic(p.getByRole('button', { name: `Cancelar la solicitud ${codigo}` }));
  await clic(p.getByRole('button', { name: 'Sí, cancelar' }));
  await p.getByRole('button', { name: `Cancelar la solicitud ${codigo}` }).waitFor({ state: 'detached', timeout: 30000 });
  return codigo;
}
async function esperarVacio(ui, topic, texto) {
  for (let i = 0; i < 30 && guardados(topic) > 0; i++) {
    await narrar(ui, `${texto}: esperando a que <b>${topic}</b> esté vacío (${guardados(topic)} mensaje(s))…`);
    await espera(5000);
  }
}
async function esperarServicio(ruta) {   // 401/403 = el servicio contesta (pide token); 503 = sigue caído
  for (let i = 0; i < 60; i++) {
    const r = await http('GET', ruta, { cabeceras: { 'X-API-KEY': CLAVE } }).catch(() => ({ estado: 0 }));
    if (r.estado !== 503 && r.estado !== 0) return;
    await espera(2000);
  }
}
async function mensajesKafka(ui, topic) {
  await ui.goto(`${KAFKA_UI}/${topic}/messages?limit=100&mode=EARLIEST`);
  await ui.waitForLoadState('networkidle').catch(() => {});
  await pausa(2500);
}
async function desplegarFila(ui, clave) {   // abre el detalle del último mensaje con esa clave (se ve el valor completo)
  const fila = ui.locator('tbody tr', { hasText: clave }).last();
  await fila.locator('td').first().click().catch(() => {});
  await pausa(1500);
}
async function ajustesKafka(ui, topic, buscar) {
  await ui.goto(`${KAFKA_UI}/${topic}/settings`);
  const fila = ui.locator('tr', { has: ui.getByText(buscar, { exact: true }) }).first();
  await fila.waitFor({ timeout: 15000 }).catch(() => {});
  await fila.evaluate((f) => { f.style.background = '#fef3c7'; f.style.outline = '3px solid #f59e0b'; f.scrollIntoView({ block: 'center' }); }).catch(() => {});
  await pausa(2000);
}
// Espera hasta que el topic compactado conserve 1 solo valor de la clave (y lo narra)
async function esperarCompactacion(ui, topic, clave) {
  const t0 = Date.now();
  for (let i = 0; i < 40; i++) {
    const n = valoresDe(topic, clave);
    await narrar(ui, `Compactación de <b>${topic}</b>: <b>${clave}</b> tiene <b>${n}</b> valor(es) · ${Math.round((Date.now() - t0) / 1000)} s`);
    if (n === 1) return true;
    await espera(5000);
  }
  return false;
}

// Paso 2.2 en ms-prestamos: la misma petición de Luis sin y con X-API-KEY (el JWT es válido en ambas)
async function clavePrestamos(ui, luisToken) {
  const GK = 'API Gateway · X-API-KEY en las rutas de ms-prestamos';
  await narrar(ui, '<b>X-API-KEY</b>: el gateway también la exige en las rutas de <b>ms-prestamos</b>');
  const sin = await peticion(ui, 'prestamos', GK, 'gw-prestamos-sin-clave-403', 'GET /api/prestamos/usuario/3 sin X-API-KEY → 403 Forbidden',
    'Luis envía su JWT válido pero no la cabecera X-API-KEY: el gateway la rechaza con 403 antes de revisar el token y la petición no llega a ms-prestamos.',
    'GET', '/api/prestamos/usuario/3', { cabeceras: { Authorization: `Bearer ${luisToken}` } });
  const con = await peticion(ui, 'prestamos', GK, 'gw-prestamos-con-clave-200', 'La misma petición con X-API-KEY: clave2026 → 200 OK',
    'Con la cabecera X-API-KEY: clave2026 y el mismo JWT, el gateway enruta a ms-prestamos y devuelve los préstamos de Luis.',
    'GET', '/api/prestamos/usuario/3', { cabeceras: { 'X-API-KEY': CLAVE, Authorization: `Bearer ${luisToken}` } });
  resultados.push(['X-API-KEY en ms-prestamos: sin clave 403, con clave 200', sin.estado === 403 && con.estado === 200]);
}
const resultados = [];
const tokenDe = async (correo) => (await http('POST', '/api/auth/login', { cuerpo: { correo, password: 'Clave2026' }, cabeceras: { 'X-API-KEY': CLAVE } })).json.token;
if (SOLO === 'clave-prestamos') {
  const evid = await abrirVentana('EVIDENCIAS', '#7c3aed', 960, 1000);
  const ui = await evid.contexto.newPage();
  await ui.goto('about:blank');
  try {
    await clavePrestamos(ui, await tokenDe('luis.paz@gmail.com'));
    for (const [n, v] of resultados) log(`${v ? '✔' : '✘'} ${n}`);
    if (!resultados.every(([, v]) => v)) process.exitCode = 1;
  } catch (e) {
    log(`ERROR: ${e.message.split('\n')[0]}`);
    process.exitCode = 1;
  } finally {
    await evid.navegador.close().catch(() => {});
    process.exit(process.exitCode ?? 0);
  }
}

// =====================================================================================
const ultimoPrestamo = Number(sql('prestamos', 'SELECT COALESCE(MAX(PreCodigo),0) FROM Prestamo') || 0);
const portal = await abrirVentana('PORTAL', '#2563eb', 0, 960);
const evid = await abrirVentana('EVIDENCIAS', '#7c3aed', 960, 1000);
const rosa = await portal.contexto.newPage();
const ui = await evid.contexto.newPage();
let luis;
let prestamosApagado = false;

try {
  // ===================================== ms-usuarios =====================================
  const K5 = 'Kafka · Actividad 5: retención (retention.ms=60000)';
  const K6 = 'Kafka · Actividad 6: log compaction (cleanup.policy=compact)';
  const GW = 'API Gateway · Paso 3: X-API-KEY y degradación elegante';
  const GWC = 'API Gateway · Código';

  await narrar(ui, '<b>ms-usuarios</b> · Kafka: el código que crea los topics y copia los eventos');
  await mostrarCodigo(ui, 'ms-usuarios/src/main/java/pe/edu/unu/biblioteca/usuarios/kafka/KafkaConfig.java',
    { desde: /^@Configuration/, marcar: [/RETENTION_MS|SEGMENT_MS|\.compact\(\)|MIN_CLEANABLE|MIN_COMPACTION|partitions\(/] });
  await foto(ui, 'usuarios', K5, 'codigo-kafkaconfig', 'KafkaConfig.java: los dos topics de ms-usuarios',
    'usuarios.eventos con retention.ms=60000 y segment.ms=10000 (actividad 5) y usuarios.estado con cleanup.policy=compact (actividad 6). ms-usuarios los crea al arrancar.', '#lienzo');
  await mostrarCodigo(ui, 'ms-usuarios/src/main/java/pe/edu/unu/biblioteca/usuarios/event/PublicadorUsuarios.java',
    { desde: /@Async/, marcar: [/kafka\.publicar/] });
  await foto(ui, 'usuarios', K5, 'codigo-publicador', 'PublicadorUsuarios.java: copia de cada evento en Kafka',
    'Después de publicar en RabbitMQ, cada UsuarioEvento se copia con la clave usuario-N en el historial (publicar) y en el topic compactado (publicarEstado). Los eventos cuenta.* no se copian porque llevan el código de verificación.', '#lienzo');
  await mostrarCodigo(ui, 'ms-usuarios/src/main/resources/application.properties', { desde: /^# Kafka/, hasta: /default\.api\.timeout/ });
  await foto(ui, 'usuarios', K5, 'codigo-properties', 'application.properties: configuración de Kafka en ms-usuarios',
    'Nombres de los topics, retención de 60 000 ms y productor idempotente con acks=all. Si Kafka no responde, el servicio no se bloquea (max.block.ms=2000).', '#lienzo');

  await ajustesKafka(ui, 'usuarios.eventos', 'retention.ms');
  await narrar(ui, 'Kafka UI · <b>usuarios.eventos</b>: <b>retention.ms = 60000</b> (1 minuto)');
  await foto(ui, 'usuarios', K5, 'topic-eventos-retencion', 'Kafka UI: configuración del topic usuarios.eventos',
    'retention.ms = 60000 (1 minuto) y segment.ms = 10000, creados por ms-usuarios.');
  await mostrarConsola(ui, 'Kafka: configuración del topic (kafka-configs.sh)', [{
    cmd: 'docker exec rediseno-kafka-1 /opt/kafka/bin/kafka-configs.sh --bootstrap-server localhost:9092 --entity-type topics --entity-name usuarios.eventos --describe',
    salida: salidaTexto(comando([...KAFKA_BIN('kafka-configs.sh'), '--entity-type', 'topics', '--entity-name', 'usuarios.eventos', '--describe']), 130),
  }]);
  await foto(ui, 'usuarios', K5, 'consola-configs-eventos', 'Consola: kafka-configs.sh confirma la retención',
    'La misma configuración leída directamente del broker.', '#lienzo');

  await ajustesKafka(ui, 'usuarios.estado', 'cleanup.policy');
  await narrar(ui, 'Kafka UI · <b>usuarios.estado</b>: <b>cleanup.policy = compact</b>');
  await foto(ui, 'usuarios', K6, 'topic-estado-compact', 'Kafka UI: configuración del topic usuarios.estado',
    'cleanup.policy = compact: Kafka conserva solo el último valor de cada clave usuario-N. 1 partición, segment.ms = 10000 y min.cleanable.dirty.ratio = 0.01.');

  await esperarVacio(ui, 'usuarios.eventos', 'ms-usuarios');
  const iniEventosU = offsets('usuarios.eventos', -1);

  // --- Rosa cambia a Pedro 4 veces ---
  await ingresar(rosa, 'rosa.vela@gmail.com');
  await narrar(rosa, 'Rosa (bibliotecaria) <b>activa y desactiva a Pedro dos veces</b>: 4 eventos con la clave <b>usuario-8</b>');
  await ir(rosa, 'Usuarios');
  await buscarUsuario(rosa, 'Pedro');
  for (const a of ['Activar', 'Desactivar', 'Activar', 'Desactivar']) await cambiarEstado(rosa, 'Pedro', a);
  await narrar(rosa, 'Pedro quedó <b>inactivo</b>, como estaba. Cada cambio pasó por RabbitMQ y se copió en Kafka');
  await foto(rosa, 'usuarios', K5, 'portal-pedro', 'Portal: Rosa activa y desactiva a Pedro dos veces',
    'Cuatro cambios reales en ms-usuarios (PATCH /api/usuarios/8/estado). Pedro termina inactivo, como estaba.');
  await pausa(2500);

  await mensajesKafka(ui, 'usuarios.eventos');
  await narrar(ui, 'Llegaron 4 mensajes a <b>usuarios.eventos</b> con la clave <b>usuario-8</b> (misma partición, en orden)');
  await foto(ui, 'usuarios', K5, 'mensajes-eventos-llegaron', 'Kafka UI: los 4 eventos en usuarios.eventos',
    'Los eventos USUARIO_ACTUALIZADO / USUARIO_DESACTIVADO con clave usuario-8, todos en la misma partición.');
  const tEventosU = Date.now();

  await mensajesKafka(ui, 'usuarios.estado');
  await narrar(ui, '<b>usuarios.estado</b> (compactado) también tiene los <b>4 valores</b> de usuario-8… por ahora');
  await foto(ui, 'usuarios', K6, 'estado-antes', 'Kafka UI: usuarios.estado antes de compactar',
    'Los 4 valores de usuario-8 (activo true/false/true/false) siguen en el segmento abierto: Kafka no compacta el segmento activo.');
  await mostrarConsola(ui, 'Kafka: leer el topic compactado desde el inicio (kafka-console-consumer.sh) · del valor se muestran los campos principales', [{
    cmd: 'docker exec rediseno-kafka-1 /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server localhost:9092 --topic usuarios.estado --from-beginning --property print.key=true --property print.offset=true',
    salida: salidaTexto(leerTopic('usuarios.estado').map(lineaCorta).join('\n'), 175),
  }]);
  await foto(ui, 'usuarios', K6, 'consola-estado-antes', 'Consola: usuarios.estado antes de compactar',
    'kafka-console-consumer muestra los 4 offsets de usuario-8.', '#lienzo');

  // --- cerrar el segmento: Jorge (otra clave) tras 12 s ---
  await narrar(rosa, 'Esperando 12 s para que el segmento de 10 s pueda cerrarse…');
  await espera(12000);
  await narrar(rosa, 'Rosa desactiva y reactiva a <b>Jorge</b>: su mensaje cierra el segmento y Kafka puede compactar el anterior');
  await buscarUsuario(rosa, 'Jorge');
  await cambiarEstado(rosa, 'Jorge', 'Desactivar');
  await cambiarEstado(rosa, 'Jorge', 'Activar');

  // --- mientras Kafka compacta: API Gateway paso 3 ---
  await narrar(ui, '<b>API Gateway</b> (puerto 8000): enrutamiento, X-API-KEY, agregación y degradación');
  await mostrarCodigo(ui, 'api-gateway/src/main/resources/application.yml', { marcar: [/- id:|Path=|uri:|api-key|rutas-protegidas/] });
  await foto(ui, 'usuarios', GWC, 'codigo-gateway-yml', 'application.yml del API Gateway: rutas y X-API-KEY',
    'Spring Cloud Gateway en el puerto 8000. Las rutas de los microservicios (usuarios, préstamos, libros y categorías) y el endpoint agregado (/api/gateway/**) exigen X-API-KEY: clave2026.', '#lienzo');
  await mostrarCodigo(ui, 'api-gateway/src/main/java/pe/edu/unu/biblioteca/gateway/filtro/FiltroApiKey.java',
    { desde: /^\/\/ Cabecera/, marcar: [/FORBIDDEN|claveValida\(|MessageDigest/] });
  await foto(ui, 'usuarios', GWC, 'codigo-filtro-apikey', 'FiltroApiKey.java: sin X-API-KEY válida responde 403',
    'Filtro que corre antes del enrutamiento: si la ruta está protegida y la cabecera falta o no coincide, responde 403 Forbidden y la petición no llega a ms-usuarios.', '#lienzo');
  await mostrarCodigo(ui, 'api-gateway/src/main/java/pe/edu/unu/biblioteca/gateway/agregado/PerfilCompletoController.java',
    { desde: /^\/\/ API Composition/, marcar: [/Mono\.zip|NO_DISPONIBLE|onErrorResume|timeout\(/] });
  await foto(ui, 'usuarios', GWC, 'codigo-agregado', 'PerfilCompletoController.java: agregación y degradación elegante',
    'Consulta en paralelo ms-usuarios y ms-prestamos (Mono.zip). Si ms-prestamos falla, onErrorResume hace de try/except y se responde "No disponible temporalmente" en lugar de un 500.', '#lienzo');

  const login = { cuerpo: { correo: 'rosa.vela@gmail.com', password: 'Clave2026' } };
  await peticion(ui, 'usuarios', GW, 'gw-sin-clave', 'Sin X-API-KEY → 403 Forbidden',
    'El login a ms-usuarios por el gateway sin la cabecera X-API-KEY es bloqueado con 403 y no llega al servicio.', 'POST', '/api/auth/login', login);
  await peticion(ui, 'usuarios', GW, 'gw-clave-mala', 'X-API-KEY equivocada → 403 Forbidden',
    'Con una clave distinta de clave2026 también se bloquea.', 'POST', '/api/auth/login', { ...login, cabeceras: { 'X-API-KEY': 'clave2025' } });
  const conClave = await peticion(ui, 'usuarios', GW, 'gw-con-clave', 'Con X-API-KEY: clave2026 → 200 OK',
    'Con la clave correcta el gateway enruta a ms-usuarios (puerto 8081 interno) y el login responde el token JWT.', 'POST', '/api/auth/login', { ...login, cabeceras: { 'X-API-KEY': CLAVE } });
  const token = conClave.json.token;
  const auth = { 'X-API-KEY': CLAVE, Authorization: `Bearer ${token}` };
  await peticion(ui, 'usuarios', GW, 'gw-ruta-usuario', 'Enrutamiento: GET /api/usuarios/3 → ms-usuarios',
    'Consulta de un usuario (Luis) enrutada a ms-usuarios a través del gateway.', 'GET', '/api/usuarios/3', { cabeceras: auth });
  await peticion(ui, 'usuarios', GW, 'gw-agregado-ok', 'Endpoint agregado: usuario + préstamos en un solo JSON',
    'GET /api/gateway/usuarios/3/perfil-completo consulta simultáneamente ms-usuarios y ms-prestamos y devuelve un único objeto (listas largas recortadas en la captura).', 'GET', '/api/gateway/usuarios/3/perfil-completo', { cabeceras: auth });

  await narrar(ui, 'Se <b>apaga ms-prestamos</b> a propósito (paso 3.2 del laboratorio)');
  const salidaStop = comando(['compose', '-p', 'rediseno', 'stop', 'ms-prestamos']);
  prestamosApagado = true;
  const estadoPs = comando(['ps', '-a', '--filter', 'name=rediseno-ms-', '--format', 'table {{.Names}}\t{{.Status}}']);
  await mostrarConsola(ui, 'Docker: apagar ms-prestamos', [
    { cmd: 'docker compose -p rediseno stop ms-prestamos', salida: salidaTexto(salidaStop) },
    { cmd: 'docker ps -a --filter name=rediseno-ms- --format "table {{.Names}}\\t{{.Status}}"', salida: salidaTexto(estadoPs) },
  ]);
  await foto(ui, 'usuarios', GW, 'docker-stop-prestamos', 'ms-prestamos apagado intencionalmente',
    'Se detiene el contenedor de ms-prestamos; ms-usuarios sigue arriba.', '#lienzo');
  const degradado = await peticion(ui, 'usuarios', GW, 'gw-degradado', 'ms-prestamos apagado → degradación elegante (200)',
    'El mismo endpoint agregado NO responde 500: devuelve los datos del usuario y "prestamos": "No disponible temporalmente".', 'GET', '/api/gateway/usuarios/3/perfil-completo', { cabeceras: auth });
  resultados.push(['Degradación elegante', degradado.estado === 200 && degradado.json.prestamos === 'No disponible temporalmente']);
  comando(['compose', '-p', 'rediseno', 'start', 'ms-prestamos']);
  prestamosApagado = false;
  await narrar(ui, 'ms-prestamos encendido de nuevo; esperando a que responda…');
  await esperarServicio('/api/prestamos/vencidos');

  // --- JWT Authorizer (documento 12) ---
  const JW = 'JWT Authorizer en el gateway (documento 12)';
  await narrar(ui, '<b>JWT Authorizer</b>: el gateway valida el token en el borde antes de llegar a ms-usuarios');
  await mostrarCodigo(ui, 'api-gateway/src/main/java/pe/edu/unu/biblioteca/gateway/filtro/FiltroJwt.java',
    { desde: /^\/\/ JWT Authorizer/, hasta: /^    private Mono<Void> responder/, marcar: [/jwt\.verify|getExpirationTime|getIssuer\(\)\)|soloBibliotecario\.stream|UNAUTHORIZED, |FORBIDDEN, |h\.set\(USUARIO/] });
  await foto(ui, 'usuarios', JW, 'codigo-jwt-authorizer', 'FiltroJwt.java: el JWT Authorizer del gateway',
    'Extrae el token de Authorization: Bearer, verifica la firma HS256, el vencimiento (exp), el emisor (iss) y el rol. Falla → 401 o 403; válido → agrega X-User-Id y X-User-Role y reenvía.', '#lienzo');
  await mostrarCodigo(ui, 'api-gateway/src/main/resources/application.yml', { desde: /# 4\. JWT AUTHORIZER/, hasta: /POST \/api\/categorias/, marcar: [/secreto|emisor|publicas|solo-bibliotecario/] });
  await foto(ui, 'usuarios', JW, 'codigo-jwt-config', 'application.yml: configuración del JWT Authorizer',
    'Clave compartida con ms-usuarios (quien firma), emisor esperado, rutas públicas (login) y acciones que exigen rol BIBLIOTECARIO.', '#lienzo');
  const loginLuis = await peticion(ui, 'usuarios', JW, 'jwt-login', 'Paso 2 · Emisión: Luis inicia sesión y recibe su JWT',
    'ms-usuarios (el emisor) responde el access token firmado con HS256. En la captura el token se muestra acortado.', 'POST', '/api/auth/login',
    { cuerpo: { correo: 'luis.paz@gmail.com', password: 'Clave2026' }, cabeceras: { 'X-API-KEY': CLAVE } });
  const tokLuis = loginLuis.json.token;
  await mostrarJwt(ui, tokLuis, 'El JWT de Luis decodificado');
  await foto(ui, 'usuarios', JW, 'jwt-decodificado', 'El JWT de Luis: Header.Payload.Signature',
    'Header con alg HS256; payload con sub=3, rol=DOCENTE, iss=ms-usuarios y exp. El payload solo está codificado en Base64Url, no cifrado: no lleva la contraseña.', '#lienzo');
  const conLuis = { 'X-API-KEY': CLAVE, Authorization: `Bearer ${tokLuis}` };
  await peticion(ui, 'usuarios', JW, 'jwt-perfil-200', 'Paso 2 · Acceso normal: su perfil con el token → 200 OK',
    'GET /api/usuarios/3 con el token de Luis: el Authorizer lo valida y la petición llega a ms-usuarios.', 'GET', '/api/usuarios/3', { cabeceras: conLuis });
  await peticion(ui, 'usuarios', JW, 'jwt-sin-token-401', 'Sin token → 401 Unauthorized',
    'La misma consulta sin Authorization se detiene en el gateway con 401.', 'GET', '/api/usuarios/3', { cabeceras: { 'X-API-KEY': CLAVE } });
  const r403 = await peticion(ui, 'usuarios', JW, 'jwt-escalado-403', 'Paso 3 · Escalado de privilegios: Luis intenta activar a Pedro → 403',
    'Con su token válido de DOCENTE, Luis intenta una acción de bibliotecario (PATCH /api/usuarios/8/estado). El Authorizer la bloquea con 403 Forbidden.', 'PATCH', '/api/usuarios/8/estado',
    { cabeceras: conLuis, cuerpo: { activo: true } });
  resultados.push(['JWT: escalado de privilegios → 403', r403.estado === 403]);
  const falso = manipular(tokLuis, 'BIBLIOTECARIO');
  await mostrarJwt(ui, falso, 'Token manipulado: "rol" cambiado a BIBLIOTECARIO sin conocer la clave');
  await foto(ui, 'usuarios', JW, 'jwt-manipulado', 'Paso 4 · Token manipulado: rol DOCENTE → BIBLIOTECARIO',
    'Se decodifica el payload, se cambia el rol y se vuelve a codificar en Base64Url. La firma es la original: ya no corresponde al nuevo payload.', '#lienzo');
  const r401 = await peticion(ui, 'usuarios', JW, 'jwt-manipulado-401', 'Paso 4 · El token manipulado → 401 Unauthorized',
    'El Authorizer recalcula la firma y no coincide: responde 401 "Token inválido o manipulado" y Pedro no cambia.', 'PATCH', '/api/usuarios/8/estado',
    { cabeceras: { 'X-API-KEY': CLAVE, Authorization: `Bearer ${falso}` }, cuerpo: { activo: true } });
  resultados.push(['JWT: token manipulado → 401', r401.estado === 401]);

  // --- compactación de usuarios.estado ---
  const compactoU = await esperarCompactacion(ui, 'usuarios.estado', 'usuario-8');
  resultados.push(['Compactación usuarios.estado', compactoU]);
  await mensajesKafka(ui, 'usuarios.estado');
  await desplegarFila(ui, 'usuario-8');
  await narrar(ui, `<b>usuarios.estado</b> compactado: de usuario-8 solo queda el <b>último valor</b> (activo = false)`);
  await foto(ui, 'usuarios', K6, 'estado-despues', 'Kafka UI: usuarios.estado después de compactar',
    'De los 4 valores de usuario-8 solo queda el último (USUARIO_DESACTIVADO, activo=false): los offsets anteriores desaparecieron. Los 2 valores de Jorge (usuario-6) siguen porque están en el segmento abierto.');
  await mostrarConsola(ui, 'Kafka: leer el topic compactado desde el inicio (kafka-console-consumer.sh) · del valor se muestran los campos principales', [{
    cmd: 'docker exec rediseno-kafka-1 /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server localhost:9092 --topic usuarios.estado --from-beginning --property print.key=true --property print.offset=true',
    salida: salidaTexto(leerTopic('usuarios.estado').map(lineaCorta).join('\n'), 175),
  }]);
  await foto(ui, 'usuarios', K6, 'consola-estado-despues', 'Consola: usuarios.estado después de compactar',
    'kafka-console-consumer confirma que para usuario-8 solo queda el último valor.', '#lienzo');

  // --- retención de usuarios.eventos ---
  for (let i = 0; i < 30 && guardados('usuarios.eventos') > 0; i++) {
    await narrar(ui, `Retención de <b>usuarios.eventos</b>: pasaron <b>${Math.round((Date.now() - tEventosU) / 1000)} s</b> · quedan ${guardados('usuarios.eventos')} mensaje(s)`);
    await espera(5000);
  }
  const vacioU = guardados('usuarios.eventos') === 0 && offsets('usuarios.eventos', -1) > iniEventosU;
  resultados.push(['Retención usuarios.eventos', vacioU]);
  await mensajesKafka(ui, 'usuarios.eventos');
  await narrar(ui, `<b>usuarios.eventos</b> vacío a los ${Math.round((Date.now() - tEventosU) / 1000)} s: Kafka borró los mensajes por tiempo`);
  await foto(ui, 'usuarios', K5, 'mensajes-eventos-borrados', 'Kafka UI: usuarios.eventos vacío tras el minuto',
    `Los mensajes se borraron solos ${Math.round((Date.now() - tEventosU) / 1000)} s después de llegar, sin que nadie los leyera.`);
  const salidaOff = ['-2', '-1'].map((t) => comando([...KAFKA_BIN('kafka-get-offsets.sh'), '--topic', 'usuarios.eventos', '--time', t]));
  await mostrarConsola(ui, 'Kafka: offsets del topic (kafka-get-offsets.sh)', [
    { cmd: 'docker exec rediseno-kafka-1 /opt/kafka/bin/kafka-get-offsets.sh --bootstrap-server localhost:9092 --topic usuarios.eventos --time -2   # primer offset que queda', salida: salidaTexto(salidaOff[0]) },
    { cmd: 'docker exec rediseno-kafka-1 /opt/kafka/bin/kafka-get-offsets.sh --bootstrap-server localhost:9092 --topic usuarios.eventos --time -1   # siguiente a escribir', salida: salidaTexto(salidaOff[1]) },
  ]);
  await foto(ui, 'usuarios', K5, 'consola-offsets', 'Consola: primer offset = siguiente offset → 0 mensajes',
    'En cada partición el primer offset que queda es igual al siguiente a escribir: no queda ningún mensaje retenido.', '#lienzo');

  // ===================================== ms-prestamos =====================================
  const GR = 'API Gateway · Enrutamiento';
  await narrar(ui, '<b>ms-prestamos</b> · Kafka: el código que crea los topics y copia los eventos');
  await mostrarCodigo(ui, 'ms-prestamos/src/main/java/pe/edu/unu/biblioteca/prestamos/kafka/KafkaConfig.java',
    { desde: /^@Configuration/, marcar: [/RETENTION_MS|SEGMENT_MS|\.compact\(\)|MIN_CLEANABLE|MIN_COMPACTION|partitions\(/] });
  await foto(ui, 'prestamos', K5, 'codigo-kafkaconfig', 'KafkaConfig.java: los dos topics de ms-prestamos',
    'prestamos.eventos con retention.ms=60000 (actividad 5) y prestamos.ejemplares con cleanup.policy=compact (actividad 6).', '#lienzo');
  await mostrarCodigo(ui, 'ms-prestamos/src/main/java/pe/edu/unu/biblioteca/prestamos/kafka/EspejoKafka.java',
    { desde: /^public class/, hasta: /^    private void enviar/, marcar: [/enviar\(topic|enviar\(topicEstado|esEjemplares\(payload\)/] });
  await foto(ui, 'prestamos', K6, 'codigo-espejo', 'EspejoKafka.java: historial y estado compactado',
    'Cada evento confirmado por RabbitMQ va a prestamos.eventos; los ejemplares.actualizados (número absoluto en uso de un libro) también van al topic compactado con la clave libro-N.', '#lienzo');
  await mostrarCodigo(ui, 'ms-prestamos/src/main/java/pe/edu/unu/biblioteca/prestamos/event/PublicadorEventos.java',
    { desde: /public void enviarPendiente/, hasta: /^    }/, marcar: [/kafka\.publicar/] });
  await foto(ui, 'prestamos', K5, 'codigo-publicador', 'PublicadorEventos.java: copia en Kafka tras la confirmación de RabbitMQ',
    'El outbox envía a RabbitMQ y, solo si el broker lo confirma, copia el evento en Kafka.', '#lienzo');

  await ajustesKafka(ui, 'prestamos.eventos', 'retention.ms');
  await narrar(ui, 'Kafka UI · <b>prestamos.eventos</b>: <b>retention.ms = 60000</b> (1 minuto)');
  await foto(ui, 'prestamos', K5, 'topic-eventos-retencion', 'Kafka UI: configuración del topic prestamos.eventos',
    'retention.ms = 60000 (1 minuto) y segment.ms = 10000, creados por ms-prestamos.');
  await ajustesKafka(ui, 'prestamos.ejemplares', 'cleanup.policy');
  await narrar(ui, 'Kafka UI · <b>prestamos.ejemplares</b>: <b>cleanup.policy = compact</b>');
  await foto(ui, 'prestamos', K6, 'topic-ejemplares-compact', 'Kafka UI: configuración del topic prestamos.ejemplares',
    'cleanup.policy = compact: Kafka conserva solo el último número de ejemplares en uso de cada libro (clave libro-N).');

  await esperarVacio(ui, 'prestamos.eventos', 'ms-prestamos');
  const iniEventosP = offsets('prestamos.eventos', -1);

  luis = await portal.contexto.newPage();   // otra pestaña = otra sesión
  await ingresar(luis, 'luis.paz@gmail.com');
  await narrar(luis, 'Luis <b>solicita y cancela «The Clean Coder» dos veces</b>: ejemplares en uso de libro-5 = +1, 0, +1, 0');
  for (let i = 0; i < 2; i++) await solicitarYCancelar(luis, 'The Clean Coder', 'Clean Coder');
  await clic(luis.getByRole('tab', { name: /Historial|Todos|Anteriores/ }).first()).catch(() => {});
  await narrar(luis, 'Las dos solicitudes quedaron <b>canceladas</b>; ms-prestamos publicó sus eventos');
  await foto(luis, 'prestamos', K5, 'portal-luis', 'Portal: Luis solicita y cancela «The Clean Coder» dos veces',
    'Cuatro operaciones reales en ms-prestamos; cada una actualiza los ejemplares en uso del libro 5.');
  await pausa(3000);

  await mensajesKafka(ui, 'prestamos.eventos');
  await narrar(ui, 'Llegaron a <b>prestamos.eventos</b>: solicitudes (clave <b>usuario-3</b>) y ejemplares en uso (clave <b>libro-5</b>)');
  await foto(ui, 'prestamos', K5, 'mensajes-eventos-llegaron', 'Kafka UI: los eventos en prestamos.eventos',
    'Eventos de solicitud (clave usuario-3) y de ejemplares en uso (clave libro-5).');
  const tEventosP = Date.now();
  await mensajesKafka(ui, 'prestamos.ejemplares');
  await narrar(ui, '<b>prestamos.ejemplares</b> (compactado) tiene <b>4 valores</b> de libro-5… por ahora');
  await foto(ui, 'prestamos', K6, 'ejemplares-antes', 'Kafka UI: prestamos.ejemplares antes de compactar',
    'Los 4 valores de libro-5 (enUso sube y baja) siguen en el segmento abierto.');
  await mostrarConsola(ui, 'Kafka: leer el topic compactado desde el inicio (kafka-console-consumer.sh) · del valor se muestran los campos principales', [{
    cmd: 'docker exec rediseno-kafka-1 /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server localhost:9092 --topic prestamos.ejemplares --from-beginning --property print.key=true --property print.offset=true',
    salida: salidaTexto(leerTopic('prestamos.ejemplares').map(lineaCorta).join('\n'), 175),
  }]);
  await foto(ui, 'prestamos', K6, 'consola-ejemplares-antes', 'Consola: prestamos.ejemplares antes de compactar',
    'kafka-console-consumer muestra los 4 offsets de libro-5.', '#lienzo');

  await narrar(luis, 'Esperando 12 s para que el segmento de 10 s pueda cerrarse…');
  await espera(12000);
  await narrar(luis, 'Luis solicita y cancela <b>«Refactoring»</b> (libro-8): su mensaje cierra el segmento anterior');
  await solicitarYCancelar(luis, 'Refactoring', 'Refactoring');

  // --- mientras Kafka compacta: enrutamiento del gateway ---
  await narrar(ui, '<b>API Gateway</b>: enrutamiento hacia ms-prestamos y los demás servicios');
  await mostrarCodigo(ui, 'api-gateway/src/main/resources/application.yml', { desde: /^spring:/, hasta: /^servicios:/, marcar: [/- id:|Path=|uri:/] });
  await foto(ui, 'prestamos', GR, 'codigo-rutas', 'application.yml del API Gateway: tabla de rutas',
    'ms-prestamos recibe /api/prestamos/**; ms-libros /api/libros/** y /api/categorias/**; ms-notificaciones su estado. Todas exigen además la cabecera X-API-KEY (paso 2.2).', '#lienzo');
  const rosaToken = (await http('POST', '/api/auth/login', { ...login, cabeceras: { 'X-API-KEY': CLAVE } })).json.token;
  const luisToken = (await http('POST', '/api/auth/login', { cuerpo: { correo: 'luis.paz@gmail.com', password: 'Clave2026' }, cabeceras: { 'X-API-KEY': CLAVE } })).json.token;
  await peticion(ui, 'prestamos', GR, 'gw-rutas', 'Rutas cargadas en el gateway (/actuator/gateway/routes)',
    'El gateway expone en solo lectura su tabla de rutas: los 4 microservicios con su URI interna (de cada predicado se muestran las rutas).', 'GET', '/actuator/gateway/routes',
    { transformar: (rutas) => rutas.map((x) => ({ route_id: x.route_id, uri: x.uri, rutas: (x.predicate.match(/Paths: \[([^\]]*)\]/) ?? [, ''])[1], filtros: x.filters })) });
  const rp = await peticion(ui, 'prestamos', GR, 'gw-prestamos', 'GET /api/prestamos/usuario/3 → ms-prestamos',
    'Luis consulta sus préstamos por el puerto 8000; el gateway reenvía la petición (con su JWT) a ms-prestamos.', 'GET', '/api/prestamos/usuario/3', { cabeceras: { 'X-API-KEY': CLAVE, Authorization: `Bearer ${luisToken}` } });
  resultados.push(['Enrutamiento ms-prestamos', rp.estado === 200]);
  await peticion(ui, 'prestamos', GR, 'gw-vencidos', 'GET /api/prestamos/vencidos → ms-prestamos (bibliotecaria)',
    'Rosa consulta los préstamos vencidos por el gateway.', 'GET', '/api/prestamos/vencidos', { cabeceras: { 'X-API-KEY': CLAVE, Authorization: `Bearer ${rosaToken}` } });
  await peticion(ui, 'prestamos', GR, 'gw-libros', 'GET /api/libros?q=refactoring → ms-libros',
    'Enrutamiento de los demás: el catálogo llega a ms-libros.', 'GET', '/api/libros?q=refactoring', { cabeceras: { 'X-API-KEY': CLAVE, Authorization: `Bearer ${luisToken}` } });
  await peticion(ui, 'prestamos', GR, 'gw-notificaciones', 'GET /api/notificaciones/salud → ms-notificaciones',
    'ms-notificaciones no tiene API propia: el gateway reescribe la ruta a /actuator/health.', 'GET', '/api/notificaciones/salud');
  await mostrarCodigo(ui, 'api-gateway/src/main/java/pe/edu/unu/biblioteca/gateway/filtro/ManejadorServicioCaido.java',
    { desde: /^\/\/ Si el microservicio/, hasta: /^    \/\/ Conexión rechazada/, marcar: [/SERVICE_UNAVAILABLE|no está disponible/] });
  await foto(ui, 'prestamos', GR, 'codigo-503', 'ManejadorServicioCaido.java: servicio apagado → 503',
    'Si el microservicio de una ruta no responde, el gateway devuelve 503 Service Unavailable con un mensaje claro en vez de un 500.', '#lienzo');
  comando(['compose', '-p', 'rediseno', 'stop', 'ms-prestamos']);
  prestamosApagado = true;
  const r503 = await peticion(ui, 'prestamos', GR, 'gw-prestamos-caido', 'ms-prestamos apagado → 503 Service Unavailable',
    'Con ms-prestamos detenido, la ruta responde 503 con el nombre del servicio caído.', 'GET', '/api/prestamos/usuario/3', { cabeceras: { 'X-API-KEY': CLAVE, Authorization: `Bearer ${luisToken}` } });
  resultados.push(['503 con ms-prestamos apagado', r503.estado === 503]);
  comando(['compose', '-p', 'rediseno', 'start', 'ms-prestamos']);
  prestamosApagado = false;
  await narrar(ui, 'ms-prestamos encendido de nuevo; esperando a que responda…');
  await esperarServicio('/api/prestamos/vencidos');

  // --- JWT Authorizer en las rutas de ms-prestamos ---
  const JP = 'JWT Authorizer en el gateway (documento 12)';
  await narrar(ui, '<b>JWT Authorizer</b> también protege las rutas de <b>ms-prestamos</b>');
  await mostrarCodigo(ui, 'api-gateway/src/main/resources/application.yml', { desde: /# 4\. JWT AUTHORIZER/, hasta: /POST \/api\/categorias/, marcar: [/\/api\/prestamos/] });
  await foto(ui, 'prestamos', JP, 'codigo-jwt-reglas', 'application.yml: reglas del JWT Authorizer para ms-prestamos',
    'Todo /api/prestamos/** exige un JWT válido; vencidos, reportes, mostrador, entrega y devolución exigen además rol BIBLIOTECARIO.', '#lienzo');
  const p401 = await peticion(ui, 'prestamos', JP, 'jwt-sin-token-401', 'Sin token → 401 Unauthorized',
    'GET /api/prestamos/usuario/3 sin Authorization: el gateway la detiene y no llega a ms-prestamos.', 'GET', '/api/prestamos/usuario/3', { cabeceras: { 'X-API-KEY': CLAVE } });
  const p403 = await peticion(ui, 'prestamos', JP, 'jwt-lector-403', 'Luis (DOCENTE) pide los préstamos vencidos → 403',
    'Token válido pero sin permiso: la lista de préstamos vencidos es solo para el bibliotecario.', 'GET', '/api/prestamos/vencidos',
    { cabeceras: { 'X-API-KEY': CLAVE, Authorization: `Bearer ${luisToken}` } });
  const claims = decodificar(luisToken.split('.')[1]);
  const ahora = Math.floor(Date.now() / 1000);
  const vencido = firmar({ ...claims, iat: ahora - 9 * 3600, exp: ahora - 3600 });
  await mostrarJwt(ui, vencido, 'Token de Luis con la firma correcta pero vencido hace 1 hora');
  await foto(ui, 'prestamos', JP, 'jwt-vencido', 'Token vencido (exp en el pasado)',
    'Token de prueba firmado con la clave correcta, con los datos de Luis, pero cuyo exp pasó hace una hora.', '#lienzo');
  const pExp = await peticion(ui, 'prestamos', JP, 'jwt-vencido-401', 'Token vencido → 401 "El token ha expirado"',
    'La firma es válida, pero el Authorizer revisa exp y lo rechaza.', 'GET', '/api/prestamos/usuario/3', { cabeceras: { 'X-API-KEY': CLAVE, Authorization: `Bearer ${vencido}` } });
  const pNone = await peticion(ui, 'prestamos', JP, 'jwt-alg-none-401', 'Ataque "alg: none": token sin firma → 401',
    'Un token con "alg": "none" y rol BIBLIOTECARIO no tiene firma: el Authorizer solo acepta HS256 y lo rechaza.', 'GET', '/api/prestamos/vencidos',
    { cabeceras: { 'X-API-KEY': CLAVE, Authorization: `Bearer ${sinFirma({ ...claims, rol: 'BIBLIOTECARIO' })}` } });
  resultados.push(['JWT en ms-prestamos: 401 / 403 / vencido / alg none', p401.estado === 401 && p403.estado === 403 && pExp.estado === 401 && pNone.estado === 401]);

  const compactoP = await esperarCompactacion(ui, 'prestamos.ejemplares', 'libro-5');
  resultados.push(['Compactación prestamos.ejemplares', compactoP]);
  await mensajesKafka(ui, 'prestamos.ejemplares');
  await desplegarFila(ui, 'libro-5');
  await narrar(ui, '<b>prestamos.ejemplares</b> compactado: de libro-5 solo queda el <b>último valor</b>');
  await foto(ui, 'prestamos', K6, 'ejemplares-despues', 'Kafka UI: prestamos.ejemplares después de compactar',
    'De los 4 valores de libro-5 solo queda el último (enUso vigente). Los de libro-8 siguen en el segmento abierto.');
  await mostrarConsola(ui, 'Kafka: leer el topic compactado desde el inicio (kafka-console-consumer.sh) · del valor se muestran los campos principales', [{
    cmd: 'docker exec rediseno-kafka-1 /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server localhost:9092 --topic prestamos.ejemplares --from-beginning --property print.key=true --property print.offset=true',
    salida: salidaTexto(leerTopic('prestamos.ejemplares').map(lineaCorta).join('\n'), 175),
  }]);
  await foto(ui, 'prestamos', K6, 'consola-ejemplares-despues', 'Consola: prestamos.ejemplares después de compactar',
    'kafka-console-consumer confirma que para libro-5 solo queda el último valor.', '#lienzo');

  for (let i = 0; i < 30 && guardados('prestamos.eventos') > 0; i++) {
    await narrar(ui, `Retención de <b>prestamos.eventos</b>: pasaron <b>${Math.round((Date.now() - tEventosP) / 1000)} s</b> · quedan ${guardados('prestamos.eventos')} mensaje(s)`);
    await espera(5000);
  }
  const vacioP = guardados('prestamos.eventos') === 0 && offsets('prestamos.eventos', -1) > iniEventosP;
  resultados.push(['Retención prestamos.eventos', vacioP]);
  await mensajesKafka(ui, 'prestamos.eventos');
  await narrar(ui, `<b>prestamos.eventos</b> vacío a los ${Math.round((Date.now() - tEventosP) / 1000)} s: Kafka borró los mensajes por tiempo`);
  await foto(ui, 'prestamos', K5, 'mensajes-eventos-borrados', 'Kafka UI: prestamos.eventos vacío tras el minuto',
    `Los mensajes se borraron solos ${Math.round((Date.now() - tEventosP) / 1000)} s después de llegar, sin que nadie los leyera.`);
  const offP = ['-2', '-1'].map((t) => comando([...KAFKA_BIN('kafka-get-offsets.sh'), '--topic', 'prestamos.eventos', '--time', t]));
  await mostrarConsola(ui, 'Kafka: offsets del topic (kafka-get-offsets.sh)', [
    { cmd: 'docker exec rediseno-kafka-1 /opt/kafka/bin/kafka-get-offsets.sh --bootstrap-server localhost:9092 --topic prestamos.eventos --time -2   # primer offset que queda', salida: salidaTexto(offP[0]) },
    { cmd: 'docker exec rediseno-kafka-1 /opt/kafka/bin/kafka-get-offsets.sh --bootstrap-server localhost:9092 --topic prestamos.eventos --time -1   # siguiente a escribir', salida: salidaTexto(offP[1]) },
  ]);
  await foto(ui, 'prestamos', K5, 'consola-offsets', 'Consola: primer offset = siguiente offset → 0 mensajes',
    'En cada partición el primer offset que queda es igual al siguiente a escribir: no queda ningún mensaje retenido.', '#lienzo');

  await clavePrestamos(ui, luisToken);

  const ok = resultados.every(([, v]) => v);
  for (const [n, v] of resultados) log(`${v ? '✔' : '✘'} ${n}`);
  log(ok ? 'VERIFICADO: todas las evidencias tomadas' : 'NO VERIFICADO: revisar los puntos marcados con ✘');
  await narrar(ui, ok ? `✅ Evidencias listas: ${manifiesto.usuarios.length} capturas de ms-usuarios y ${manifiesto.prestamos.length} de ms-prestamos` : '✘ Alguna verificación falló');
  if (!ok) process.exitCode = 1;
} catch (e) {
  log(`ERROR: ${e.message.split('\n').slice(0, 4).join(' | ')}`);
  process.exitCode = 1;
} finally {
  if (prestamosApagado) comando(['compose', '-p', 'rediseno', 'start', 'ms-prestamos']);
  sql('prestamos', `DELETE FROM Prestamo WHERE PreCodigo > ${ultimoPrestamo} AND UsuCodigo = 3 AND PreEstado = 'CANCELADO'`);
  log('Préstamos cancelados de la simulación borrados.');
  if (!INVISIBLE) { log('Las ventanas se cierran en 15 s; luego se arma el Word.'); await espera(15000); }
  await portal.navegador.close().catch(() => {});
  await evid.navegador.close().catch(() => {});
  process.exit(process.exitCode ?? 0);
}
