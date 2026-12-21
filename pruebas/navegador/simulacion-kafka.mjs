// Actividad 5 (Kafka): topic con retention.ms=60000 y verificación de que los mensajes se borran al minuto.
// Ventana izquierda: el portal (pestañas de Rosa y de Luis) genera eventos reales en ms-usuarios y ms-prestamos.
// Ventana derecha: Kafka UI muestra los topics; al pasar 1 minuto los mensajes desaparecen.
// Requisitos: sistema levantado (docker compose -p rediseno up -d), Kafka UI en http://localhost:8090 y Chrome.
// Uso: doble clic en pruebas/SIMULAR-KAFKA.bat   (o: cd pruebas/navegador && node simulacion-kafka.mjs)
import { chromium } from 'playwright-core';
import { execFileSync } from 'node:child_process';

const PORTAL = 'http://localhost:8080';
const KAFKA_UI = 'http://localhost:8090/ui/clusters/biblioteca/all-topics';
const TOPICS = ['usuarios.eventos', 'prestamos.eventos'];
const INVISIBLE = process.env.HEADLESS === '1';
const LENTO = Number(process.env.LENTO ?? (INVISIBLE ? 0.1 : 1));
const pausa = (ms) => new Promise((r) => setTimeout(r, ms * LENTO));
const espera = (ms) => new Promise((r) => setTimeout(r, ms));   // tiempo real (no se acelera)
const log = (t) => console.log(`[${new Date().toLocaleTimeString()}] ${t}`);

// ---------- Kafka y BD por Docker ----------
const docker = (...a) => execFileSync('docker', a, { encoding: 'utf8', stdio: ['ignore', 'pipe', 'pipe'] }).trim();
function offsets(topic, tiempo) {   // -2 = primer offset que aún existe, -1 = siguiente offset a escribir
  return docker('exec', 'rediseno-kafka-1', '/opt/kafka/bin/kafka-get-offsets.sh', '--bootstrap-server', 'localhost:9092',
    '--topic', topic, '--time', String(tiempo))
    .split('\n').reduce((s, l) => s + Number(l.split(':')[2] || 0), 0);
}
const estado = (t) => { const ini = offsets(t, -2), fin = offsets(t, -1); return { ini, fin, guardados: fin - ini }; };
const resumen = () => TOPICS.map((t) => { const e = estado(t); return `${t}: <b>${e.guardados}</b> mensaje(s)`; }).join(' · ');
const sqlPrestamos = (c) => docker('exec', 'rediseno-db-prestamos-1', 'sh', '-c', `mysql -uroot -p"$MYSQL_ROOT_PASSWORD" bd_prestamos -N -B -e "${c}" 2>/dev/null`);

// ---------- ventanas y narración ----------
async function prepararContexto(contexto, quien, color) {
  await contexto.addInitScript(({ quien, color }) => {
    const pintar = () => {
      if (!document.body) return;
      let b = document.getElementById('__sim');
      if (!b) {
        b = document.createElement('div');
        b.id = '__sim';
        Object.assign(b.style, {
          position: 'fixed', left: '0', right: '0', bottom: '0', zIndex: '2147483647', pointerEvents: 'none',
          background: 'rgba(17,24,39,.94)', color: '#fff', font: '600 17px/1.35 system-ui, sans-serif',
          padding: '12px 16px', display: 'flex', gap: '12px', alignItems: 'center', boxShadow: '0 -4px 16px rgba(0,0,0,.25)',
        });
        document.body.appendChild(b);
      }
      const html = `<span style="background:${color};padding:5px 12px;border-radius:8px;white-space:nowrap">${quien}</span>`
        + `<span style="flex:1">${sessionStorage.getItem('__narracion') || ''}</span>`;
      if (b.innerHTML !== html) b.innerHTML = html;
    };
    window.__pintar = pintar;
    document.addEventListener('DOMContentLoaded', pintar);
    setInterval(pintar, 400);
  }, { quien, color });
}
async function abrirVentana(quien, color, x) {
  const navegador = await chromium.launch({
    channel: 'chrome', headless: INVISIBLE, slowMo: 120 * LENTO,
    args: [`--window-position=${x},0`, '--window-size=960,1040', '--no-first-run', '--no-default-browser-check'],
  });
  const contexto = await navegador.newContext({ viewport: null, locale: 'es-PE' });
  await prepararContexto(contexto, quien, color);
  return { navegador, contexto };
}
async function narrar(p, texto, quien) {
  log(`${quien}: ${texto.replace(/<[^>]+>/g, '')}`);
  await p.evaluate((t) => { sessionStorage.setItem('__narracion', t); window.__pintar?.(); }, texto).catch(() => {});
  await pausa(1500);
}
async function clic(loc) {
  await loc.waitFor({ state: 'visible', timeout: 30000 });
  await loc.scrollIntoViewIfNeeded();
  const el = await loc.elementHandle();
  await el.evaluate((e) => { e.style.outline = '4px solid #f59e0b'; e.style.outlineOffset = '3px'; });
  await pausa(700);
  await loc.click();
  await el.evaluate((e) => { e.style.outline = ''; }).catch(() => {});
  await el.dispose();
}
async function escribir(loc, texto) {
  await loc.waitFor({ state: 'visible', timeout: 30000 });
  await loc.click();
  await loc.fill('');
  await loc.pressSequentially(texto, { delay: 70 * LENTO });
}
async function ingresar(p, correo) {
  await p.goto(`${PORTAL}/ingresar`);
  await escribir(p.getByLabel('Correo', { exact: true }), correo);
  await escribir(p.getByLabel('Contraseña', { exact: true }), 'Clave2026');
  await clic(p.getByRole('button', { name: 'Ingresar', exact: true }));
  await p.waitForURL((u) => !u.pathname.startsWith('/ingresar'), { timeout: 30000 });
}
const ir = (p, enlace) => clic(p.getByRole('navigation', { name: 'Menú principal' }).getByRole('link', { name: enlace }));

// =====================================================================================
const ultimoPrestamo = Number(sqlPrestamos('SELECT COALESCE(MAX(PreCodigo),0) FROM Prestamo') || 0);
const portal = await abrirVentana('PORTAL', '#2563eb', 0);
const kafka = await abrirVentana('KAFKA · actividad 5', '#7c3aed', 960);
const rosa = await portal.contexto.newPage();
const ui = await kafka.contexto.newPage();
let luis;

try {
  // ---------- 0. El topic y su retención ----------
  await ui.goto(`${KAFKA_UI}/usuarios.eventos/settings`);
  await narrar(ui, 'Topic <b>usuarios.eventos</b> (lo crea ms-usuarios): <b>retention.ms = 60000</b> → 1 minuto', 'Kafka');
  await ui.getByText('retention.ms', { exact: true }).scrollIntoViewIfNeeded().catch(() => {});
  await pausa(3500);
  await ui.goto(`${KAFKA_UI}/prestamos.eventos/settings`);
  await narrar(ui, 'Topic <b>prestamos.eventos</b> (lo crea ms-prestamos): también <b>retention.ms = 60000</b>', 'Kafka');
  await ui.getByText('retention.ms', { exact: true }).scrollIntoViewIfNeeded().catch(() => {});
  await pausa(3500);

  await ui.goto(KAFKA_UI);
  for (let i = 0; i < 18 && TOPICS.some((t) => estado(t).guardados > 0); i++) {
    await narrar(ui, `Esperando a que los topics estén vacíos para empezar… ${resumen()}`, 'Kafka');
    await espera(5000);
    await ui.reload();
  }
  const inicio = Object.fromEntries(TOPICS.map((t) => [t, estado(t).fin]));
  await narrar(ui, `Topics vacíos al empezar: ${resumen()}`, 'Kafka');

  // ---------- 1. ms-usuarios publica eventos ----------
  await ingresar(rosa, 'rosa.vela@gmail.com');
  await narrar(rosa, '1 · Rosa (bibliotecaria) activa y vuelve a desactivar a Pedro: <b>ms-usuarios</b> publica 2 eventos', 'Rosa');
  await ir(rosa, 'Usuarios');
  await escribir(rosa.getByLabel('Buscar usuario'), 'Pedro');
  await clic(rosa.locator('form[role="search"]').getByRole('button', { name: 'Buscar' }));
  await clic(rosa.getByRole('button', { name: /^Activar a Pedro/ }));
  await clic(rosa.getByRole('button', { name: 'Activar', exact: true }));
  await clic(rosa.getByRole('button', { name: /^Desactivar a Pedro/ }));
  await clic(rosa.getByRole('button', { name: 'Desactivar', exact: true }));
  await rosa.getByRole('button', { name: /^Activar a Pedro/ }).waitFor({ timeout: 30000 });
  await narrar(rosa, 'Pedro quedó inactivo como estaba. Cada cambio viajó por RabbitMQ y se copió en Kafka', 'Rosa');

  await pausa(2000);
  await ui.goto(`${KAFKA_UI}/usuarios.eventos/messages?limit=100&mode=LATEST`);
  await narrar(ui, 'Llegaron a <b>usuarios.eventos</b>: clave <b>usuario-8</b> → los dos en la misma partición, en orden', 'Kafka');
  await pausa(4000);

  // ---------- 2. ms-prestamos publica eventos ----------
  luis = await portal.contexto.newPage();   // otra pestaña = otra sesión (sessionStorage)
  await ingresar(luis, 'luis.paz@gmail.com');
  await narrar(luis, '2 · Luis solicita «The Clean Coder» y luego cancela: <b>ms-prestamos</b> publica sus eventos', 'Luis');
  await ir(luis, 'Catálogo');
  await escribir(luis.getByLabel('Buscar en el catálogo'), 'Clean Coder');
  await clic(luis.getByRole('button', { name: 'Buscar', exact: true }));
  await clic(luis.getByRole('button', { name: 'Solicitar The Clean Coder' }));
  await pausa(800);
  await clic(luis.getByRole('button', { name: 'Confirmar solicitud' }));
  const alerta = luis.getByText(/Código de recojo R-\d{6}/);
  await alerta.waitFor({ timeout: 30000 });
  const codigo = (await alerta.textContent()).match(/R-\d{6}/)[0];
  await narrar(luis, `Solicitud ${codigo} registrada. Ahora la cancela`, 'Luis');
  await clic(luis.getByRole('link', { name: 'Ver mis préstamos' }));
  await clic(luis.getByRole('tab', { name: /Por recoger/ }));
  await clic(luis.getByRole('button', { name: `Cancelar la solicitud ${codigo}` }));
  await clic(luis.getByRole('button', { name: 'Sí, cancelar' }));
  await pausa(1500);
  await narrar(luis, 'Solicitud cancelada', 'Luis');

  await pausa(3000);
  await ui.goto(`${KAFKA_UI}/prestamos.eventos/messages?limit=100&mode=LATEST`);
  await narrar(ui, 'Llegaron a <b>prestamos.eventos</b>: la solicitud (clave <b>usuario-3</b>) y los ejemplares en uso (clave <b>libro-5</b>)', 'Kafka');
  await pausa(4000);

  // ---------- 3. Retención: esperar 1 minuto ----------
  const t0 = Date.now();
  await ui.goto(KAFKA_UI);
  for (let s = 0; s < 150; s += 10) {
    const r = resumen();
    const seg = Math.round((Date.now() - t0) / 1000);
    await narrar(ui, `3 · Retención de 60 s: pasaron <b>${seg} s</b> · ${r}`, 'Kafka');
    await narrar(luis ?? rosa, `Esperando la retención de Kafka (${seg} s)… mira la ventana derecha`, 'Portal');
    if (seg > 30 && TOPICS.every((t) => estado(t).guardados === 0)) break;
    await espera(10000);
    await ui.reload();
  }
  await ui.reload();
  const fin = Object.fromEntries(TOPICS.map((t) => [t, estado(t)]));
  await narrar(ui, `Kafka borró los mensajes: ${resumen()}`, 'Kafka');
  await pausa(3000);

  // ---------- 4. Comprobación final ----------
  await ui.goto(`${KAFKA_UI}/usuarios.eventos/messages?limit=100&mode=LATEST`);
  await narrar(ui, `<b>usuarios.eventos</b> vacío: el primer offset que queda pasó a <b>${fin['usuarios.eventos'].ini}</b> (los offsets ${inicio['usuarios.eventos']}–${fin['usuarios.eventos'].fin - 1} se borraron)`, 'Kafka');
  await pausa(4000);
  await ui.goto(`${KAFKA_UI}/prestamos.eventos/messages?limit=100&mode=LATEST`);
  await narrar(ui, `<b>prestamos.eventos</b> vacío: primer offset <b>${fin['prestamos.eventos'].ini}</b> = siguiente a escribir. Nadie los leyó: Kafka los borró por tiempo`, 'Kafka');
  const ok = TOPICS.every((t) => fin[t].guardados === 0 && fin[t].fin > inicio[t]);
  log(ok ? 'VERIFICADO: los mensajes se escribieron y Kafka los borró tras 1 minuto' : 'NO VERIFICADO: revisar los offsets');
  await narrar(luis ?? rosa, ok ? '✅ Actividad 5 verificada: los mensajes se borraron tras 1 minuto' : '✘ No se pudo verificar el borrado', 'Portal');
  if (!ok) process.exitCode = 1;
} catch (e) {
  log(`ERROR: ${e.message.split('\n').slice(0, 4).join(' | ')}`);
  process.exitCode = 1;
} finally {
  sqlPrestamos(`DELETE FROM Prestamo WHERE PreCodigo > ${ultimoPrestamo} AND UsuCodigo = 3 AND PreEstado = 'CANCELADO'`);
  log('Préstamos de la simulación borrados. Las ventanas quedan abiertas: ciérralas cuando quieras.');
  if (INVISIBLE) { await portal.navegador.close(); await kafka.navegador.close(); process.exit(process.exitCode ?? 0); }
  await Promise.all([portal.navegador, kafka.navegador].map((n) => new Promise((r) => n.on('disconnected', r))));
}
