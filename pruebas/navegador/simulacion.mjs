// Simulación VISIBLE del sistema: dos ventanas de Chrome usan el portal como lo haría una persona.
//   Izquierda: Luis (docente, lector)      Derecha: Rosa (bibliotecaria)
// En medio se apagan microservicios con Docker para ver que el resto sigue funcionando.
// Requisitos: sistema levantado (docker compose -p rediseno up -d) y Google Chrome instalado.
// Uso: doble clic en pruebas/SIMULAR-EN-NAVEGADOR.bat   (o: cd pruebas/navegador && npm run simular)
import { chromium } from 'playwright-core';
import { execFileSync } from 'node:child_process';

const PORTAL = 'http://localhost:8080';
const MAILPIT = 'http://localhost:8025';
const LENTO = Number(process.env.LENTO ?? (process.env.HEADLESS === '1' ? 0.1 : 1));           // LENTO=2 para ir más despacio
const pausa = (ms) => new Promise((r) => setTimeout(r, ms * LENTO));

// ---------- consola: lo mismo que se narra en pantalla ----------
let numero = 0;
const log = (t) => console.log(`[${new Date().toLocaleTimeString()}] ${t}`);

// ---------- Docker ----------
const docker = (...args) => execFileSync('docker', args, { encoding: 'utf8', stdio: ['ignore', 'pipe', 'pipe'] }).trim();
const sqlPrestamos = (consulta) =>
  docker('exec', 'rediseno-db-prestamos-1', 'sh', '-c', `mysql -uroot -p"$MYSQL_ROOT_PASSWORD" bd_prestamos -N -B -e "${consulta}" 2>/dev/null`);

async function apagar(servicio) {
  await todos((p) => banner(p, `⛔ ${servicio} APAGADO`, '#b91c1c'));
  log(`docker compose stop ${servicio}`);
  docker('compose', '-p', 'rediseno', 'stop', servicio);
}
async function encender(servicio) {
  await todos((p) => banner(p, `⏳ Encendiendo ${servicio}…`, '#b45309'));
  const desde = new Date().toISOString();
  log(`docker compose start ${servicio}`);
  docker('compose', '-p', 'rediseno', 'start', servicio);
  for (let i = 0; i < 120; i++) {
    if (docker('logs', '--since', desde, `rediseno-${servicio}-1`).includes('Started Ms')) break;
    await new Promise((r) => setTimeout(r, 1000));
  }
  await pausa(2000);
  await todos((p) => banner(p, `✅ ${servicio} encendido de nuevo`, '#15803d'));
}

// ---------- ventanas ----------
const ventanas = [];
async function abrirVentana(quien, color, x) {
  const navegador = await chromium.launch({
    channel: 'chrome',
    headless: process.env.HEADLESS === '1',   // HEADLESS=1: ensayo rápido sin ventanas
    slowMo: 120 * LENTO,
    args: [`--window-position=${x},0`, '--window-size=960,1040', '--no-first-run', '--no-default-browser-check'],
  });
  const contexto = await navegador.newContext({ viewport: null, locale: 'es-PE' });
  await prepararContexto(contexto, quien, color);
  const pagina = await contexto.newPage();
  ventanas.push(pagina);
  return { navegador, contexto, pagina };
}

// Barra inferior con quién es y qué está haciendo; sobrevive a recargas (sessionStorage)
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
      const texto = sessionStorage.getItem('__narracion') || '';
      const aviso = sessionStorage.getItem('__banner') || '';
      const colorAviso = sessionStorage.getItem('__bannerColor') || '#b91c1c';
      const html = `<span style="background:${color};padding:5px 12px;border-radius:8px;white-space:nowrap">${quien}</span>`
        + `<span style="flex:1">${texto}</span>`
        + (aviso ? `<span style="background:${colorAviso};padding:5px 12px;border-radius:8px;white-space:nowrap">${aviso}</span>` : '');
      if (b.innerHTML !== html) b.innerHTML = html;
    };
    window.__pintar = pintar;
    document.addEventListener('DOMContentLoaded', pintar);
    setInterval(pintar, 400);
  }, { quien, color });
}

async function narrar(p, texto) {
  log(`${p.__quien}: ${texto}`);
  await p.evaluate((t) => { sessionStorage.setItem('__narracion', t); window.__pintar?.(); }, texto).catch(() => {});
  await pausa(1200);
}
async function banner(p, texto, color) {
  await p.evaluate(([t, c]) => {
    sessionStorage.setItem('__banner', t); sessionStorage.setItem('__bannerColor', c); window.__pintar?.();
  }, [texto, color]).catch(() => {});
}
const todos = (f) => Promise.all(ventanas.map(f));

// Resalta el elemento, espera un momento y hace clic (para que se vea qué se pulsa)
async function clic(loc) {
  await loc.waitFor({ state: 'visible', timeout: 30000 });
  await loc.scrollIntoViewIfNeeded();
  const el = await loc.elementHandle();   // el botón puede desaparecer al pulsarlo: se quita el resaltado sobre el elemento, sin volver a buscarlo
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
  await narrar(p, `Inicia sesión con ${correo}`);
  await escribir(p.getByLabel('Correo', { exact: true }), correo);
  await escribir(p.getByLabel('Contraseña', { exact: true }), 'Clave2026');
  await clic(p.getByRole('button', { name: 'Ingresar', exact: true }));
  await p.waitForURL((u) => !u.pathname.startsWith('/ingresar'), { timeout: 30000 });
}
const ir = async (p, enlace) => clic(p.getByRole('navigation', { name: 'Menú principal' }).getByRole('link', { name: enlace }));

// =====================================================================================
const ultimoPrestamo = Number(sqlPrestamos('SELECT COALESCE(MAX(PreCodigo),0) FROM Prestamo') || 0);
const { navegador: navLuis, contexto: ctxLuis, pagina: luis } = await abrirVentana('LUIS · lector', '#2563eb', 0);
const { navegador: navRosa, pagina: rosa } = await abrirVentana('ROSA · bibliotecaria', '#15803d', 960);
luis.__quien = 'Luis'; rosa.__quien = 'Rosa';

try {
  // ---------- 1. El lector se atiende solo ----------
  await ingresar(luis, 'luis.paz@gmail.com');
  await narrar(luis, '1 · Luis busca un libro en el catálogo, sin pasar por la bibliotecaria');
  await ir(luis, 'Catálogo');
  await escribir(luis.getByLabel('Buscar en el catálogo'), 'Clean Coder');
  await clic(luis.getByRole('button', { name: 'Buscar', exact: true }));
  await narrar(luis, 'Encontró «The Clean Coder» y lo solicita');
  await clic(luis.getByRole('button', { name: 'Solicitar The Clean Coder' }));
  await pausa(800);
  await clic(luis.getByRole('button', { name: 'Confirmar solicitud' }));
  const alerta = luis.getByText(/Código de recojo R-\d{6}/);
  await alerta.waitFor({ timeout: 30000 });
  const codigo = (await alerta.textContent()).match(/R-\d{6}/)[0];
  await narrar(luis, `Recibe su código de recojo ${codigo}: un ejemplar queda apartado 48 horas`);
  await pausa(2000);
  await clic(luis.getByRole('link', { name: 'Ver mis préstamos' }));
  await clic(luis.getByRole('tab', { name: /Por recoger/ }));
  await narrar(luis, `En «Mis préstamos» ve la solicitud ${codigo} pendiente de recoger`);

  // ---------- 2. Mostrador: entrega con el código ----------
  await ingresar(rosa, 'rosa.vela@gmail.com');
  await narrar(rosa, `2 · Luis llega al mostrador con el código ${codigo} y su DNI`);
  await ir(rosa, 'Mostrador');
  const formCodigo = rosa.locator('form').filter({ has: rosa.getByLabel('Código de recojo') });
  await escribir(rosa.getByLabel('Código de recojo'), codigo);
  await clic(formCodigo.getByRole('button', { name: 'Buscar' }));
  await narrar(rosa, 'Rosa ve los datos del lector y del libro para verificar su identidad');
  await clic(rosa.getByRole('button', { name: 'Entregar', exact: true }));
  await escribir(rosa.getByLabel('Documento que presenta el lector'), '70000003');
  await clic(rosa.getByRole('button', { name: 'Entregar libro' }));
  await rosa.getByText(`${codigo} entregado`).waitFor({ timeout: 30000 });
  await narrar(rosa, `Libro entregado: el plazo de 14 días empieza ahora`);

  await luis.reload();
  await clic(luis.getByRole('tab', { name: /Activos/ }));
  await narrar(luis, 'Luis ya ve el libro como préstamo activo, con su fecha de devolución');

  // ---------- 3. Correos ----------
  const correo = await ctxLuis.newPage();
  correo.__quien = 'Luis';
  await correo.goto(MAILPIT);
  await narrar(correo, '3 · Los correos llegaron solos (por eventos de RabbitMQ): solicitud y comprobante');
  await pausa(4000);
  await correo.close();

  // ---------- 4. ms-libros apagado ----------
  await apagar('ms-libros');
  await narrar(luis, '4 · ms-libros está APAGADO: Luis intenta ver el catálogo…');
  await ir(luis, 'Catálogo');
  await luis.getByText('No pudimos cargar el catálogo').waitFor({ timeout: 40000 });
  await narrar(luis, 'El catálogo no está disponible (es de ms-libros)…');
  await ir(luis, 'Mis préstamos');
  await clic(luis.getByRole('tab', { name: /Activos/ }));
  await narrar(luis, '…pero «Mis préstamos» sigue funcionando: ms-prestamos tiene su copia de los libros');

  await narrar(rosa, 'Con ms-libros apagado, Rosa recibe la devolución de Luis');
  await escribir(rosa.getByLabel('Código universitario'), '2020000003');
  await clic(rosa.locator('form[role="search"]').getByRole('button', { name: 'Buscar' }));
  await clic(rosa.getByRole('button', { name: 'Devolver The Clean Coder' }));
  await clic(rosa.getByRole('button', { name: 'Confirmar devolución' }));
  await rosa.getByText(/Devolución registrada/).waitFor({ timeout: 30000 });
  await narrar(rosa, 'Devolución registrada a tiempo, aunque ms-libros sigue apagado');

  await encender('ms-libros');
  await narrar(luis, 'ms-libros volvió: recibe de su cola lo que pasó mientras estuvo apagado');
  await ir(luis, 'Catálogo');
  await escribir(luis.getByLabel('Buscar en el catálogo'), 'Clean Coder');
  await clic(luis.getByRole('button', { name: 'Buscar', exact: true }));
  await narrar(luis, 'El catálogo vuelve y muestra los ejemplares disponibles al día');
  await pausa(1500);

  // ---------- 5. ms-usuarios apagado ----------
  await apagar('ms-usuarios');
  await narrar(luis, '5 · ms-usuarios está APAGADO: Luis ya tenía la sesión abierta y solicita otro libro');
  await escribir(luis.getByLabel('Buscar en el catálogo'), 'Refactoring');
  await clic(luis.getByRole('button', { name: 'Buscar', exact: true }));
  await clic(luis.getByRole('button', { name: 'Solicitar Refactoring' }));
  await pausa(800);
  await clic(luis.getByRole('button', { name: 'Confirmar solicitud' }));
  const alerta2 = luis.getByText(/Código de recojo R-\d{6}/);
  await alerta2.waitFor({ timeout: 30000 });
  const codigo2 = (await alerta2.textContent()).match(/R-\d{6}/)[0];
  await narrar(luis, `Solicitud ${codigo2} registrada sin ms-usuarios: el token se valida en cada servicio`);

  await narrar(rosa, 'Rosa busca a Luis en el mostrador: antes esto necesitaba a ms-usuarios');
  await clic(rosa.getByRole('button', { name: 'Atender a otro lector' }));
  await escribir(rosa.getByLabel('Código universitario'), '2020000003');
  await clic(rosa.locator('form[role="search"]').getByRole('button', { name: 'Buscar' }));
  await narrar(rosa, 'La ficha de Luis aparece igual: ms-prestamos tiene su copia de los lectores');
  await pausa(1500);

  // Ana, sin sesión, en una ventana aparte
  const ctxAna = await navRosa.newContext({ viewport: null, locale: 'es-PE' });
  await prepararContexto(ctxAna, 'ANA · alumna', '#7c3aed');
  const intento = await ctxAna.newPage();
  intento.__quien = 'Ana';
  await intento.goto(`${PORTAL}/ingresar`);
  await narrar(intento, 'Lo único que no funciona sin ms-usuarios es iniciar sesión:');
  await escribir(intento.getByLabel('Correo', { exact: true }), 'ana.rios@gmail.com');
  await escribir(intento.getByLabel('Contraseña', { exact: true }), 'Clave2026');
  await clic(intento.getByRole('button', { name: 'Ingresar', exact: true }));
  await intento.getByText(/Servicio no disponible/).waitFor({ timeout: 40000 });
  await narrar(intento, 'El portal avisa «Servicio no disponible» en lugar de romperse');
  await pausa(2000);
  await ctxAna.close();
  await encender('ms-usuarios');

  // ---------- 6. Cierre ----------
  await narrar(luis, `6 · Luis ya no necesita el libro y cancela la solicitud ${codigo2}`);
  await clic(luis.getByRole('link', { name: 'Ver mis préstamos' }));   // desde la ventana «Solicitud registrada»
  await clic(luis.getByRole('tab', { name: /Por recoger/ }));
  await clic(luis.getByRole('button', { name: `Cancelar la solicitud ${codigo2}` }));
  await clic(luis.getByRole('button', { name: 'Sí, cancelar' }));
  await pausa(1500);
  await todos((p) => banner(p, '✅ Simulación terminada', '#15803d'));
  await narrar(luis, 'Fin: el lector se atendió solo y cada servicio siguió funcionando sin los demás');
  await narrar(rosa, 'Fin de la simulación. Puedes cerrar estas ventanas.');
  log('Simulación terminada correctamente');
} catch (e) {
  log(`ERROR: ${e.message.split('\n').slice(0, 4).join(' | ')}`);
  await todos((p) => banner(p, '✘ La simulación se detuvo: ver la consola', '#b91c1c'));
  process.exitCode = 1;
} finally {
  // Deja todo como estaba: servicios encendidos y sin los préstamos de la simulación
  for (const s of ['ms-libros', 'ms-usuarios']) {
    if (!docker('ps', '--format', '{{.Names}}').includes(`rediseno-${s}-1`)) docker('compose', '-p', 'rediseno', 'start', s);
  }
  sqlPrestamos(`DELETE FROM Prestamo WHERE PreCodigo > ${ultimoPrestamo} AND UsuCodigo = 3 AND PreEstado IN ('CANCELADO','DEVUELTO','DEVUELTO_CON_RETRASO')`);
  // Una solicitud que quedó a medias (si algo falló) se cancela por la API para no bloquear la próxima corrida
  const pendientes = sqlPrestamos(`SELECT PreCodigo FROM Prestamo WHERE PreCodigo > ${ultimoPrestamo} AND UsuCodigo = 3 AND PreEstado = 'SOLICITADO'`);
  for (const id of pendientes.split(/\s+/).filter(Boolean)) {
    await luis.evaluate(async (id) => {
      const token = sessionStorage.getItem('biblioteca.token');
      await fetch(`/api/prestamos/${id}/cancelar`, { method: 'PATCH', headers: { Authorization: `Bearer ${token}` } });
    }, id).catch(() => {});
  }
  sqlPrestamos(`DELETE FROM Prestamo WHERE PreCodigo > ${ultimoPrestamo} AND UsuCodigo = 3 AND PreEstado IN ('CANCELADO','DEVUELTO','DEVUELTO_CON_RETRASO')`);
  log('Préstamos de la simulación borrados. Las ventanas quedan abiertas: ciérralas cuando quieras.');
  if (process.env.HEADLESS === '1') { await navLuis.close(); await navRosa.close(); process.exit(process.exitCode ?? 0); }
  await Promise.all([
    new Promise((r) => navLuis.on('disconnected', r)),
    new Promise((r) => navRosa.on('disconnected', r)),
  ]);
}
