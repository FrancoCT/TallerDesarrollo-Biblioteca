// Arma un documento Word por microservicio con las capturas de evidencias/<servicio>/ y su descripción
// (evidencias.json, que escribe evidencias.mjs). Uso: node informe-word.mjs
import {
  AlignmentType, BorderStyle, Document, Footer, HeadingLevel, ImageRun, Packer, PageNumber,
  Paragraph, ShadingType, Table, TableCell, TableRow, TextRun, WidthType,
} from 'docx';
import { readFileSync, writeFileSync, existsSync } from 'node:fs';
import path from 'node:path';

const RAIZ = path.resolve(import.meta.dirname, '..', '..');
const FUENTE = 'Arial';
const ANCHO_UTIL = 9026;           // A4 (11906) menos márgenes de 1440 a cada lado, en DXA
const ANCHO_PX = 602;              // ese ancho en píxeles (96 ppp)
const ALTO_MAX_PX = 760;           // que una figura quepa en una página con su título

const SERVICIOS = {
  'ms-usuarios': {
    titulo: 'Evidencias — ms-usuarios',
    intro: 'Capturas tomadas del sistema en funcionamiento (Docker): el portal, Kafka UI, consultas reales al API Gateway '
      + 'y el código fuente. Corresponden a las actividades 5 y 6 de Kafka (documento 10) y al paso 3 del laboratorio '
      + 'de API Gateway (documento 11) y al JWT Authorizer (documento 12) aplicados al microservicio de usuarios.',
    resumen: [
      ['Kafka · Actividad 5', 'Topic usuarios.eventos con retention.ms=60000: los mensajes se borran solos al minuto.'],
      ['Kafka · Actividad 6', 'Topic usuarios.estado con cleanup.policy=compact: de cada usuario-N queda solo el último valor.'],
      ['API Gateway · Paso 3', 'Pruebas con curl: sin X-API-KEY → 403; con clave2026 → 200; endpoint agregado; con ms-prestamos apagado → "No disponible temporalmente".'],
      ['JWT Authorizer', 'Emisión del token (login), acceso con token → 200, sin token → 401, escalado de privilegios → 403, token manipulado → 401.'],
    ],
  },
  'ms-prestamos': {
    titulo: 'Evidencias — ms-prestamos',
    intro: 'Capturas tomadas del sistema en funcionamiento (Docker): el portal, Kafka UI, consultas reales al API Gateway '
      + 'y el código fuente. Corresponden a las actividades 5 y 6 de Kafka (documento 10) y al enrutamiento del '
      + 'API Gateway (documento 11) para el microservicio de préstamos y los demás servicios, y al JWT Authorizer (documento 12) en sus rutas.',
    resumen: [
      ['Kafka · Actividad 5', 'Topic prestamos.eventos con retention.ms=60000: los mensajes se borran solos al minuto.'],
      ['Kafka · Actividad 6', 'Topic prestamos.ejemplares con cleanup.policy=compact: de cada libro-N queda solo el último número en uso.'],
      ['API Gateway · Enrutamiento', 'El puerto 8000 enruta a ms-prestamos, ms-libros y ms-notificaciones; si un servicio está apagado responde 503.'],
      ['JWT Authorizer', 'Rutas de préstamos: sin token → 401, lector en una acción de bibliotecario → 403, token vencido → 401, ataque alg:none → 401.'],
    ],
  },
};

function tamanoPng(archivo) {   // ancho y alto están en la cabecera IHDR del PNG
  const b = readFileSync(archivo);
  return { ancho: b.readUInt32BE(16), alto: b.readUInt32BE(20) };
}
function escalar({ ancho, alto }) {
  let f = Math.min(1, ANCHO_PX / ancho);
  if (alto * f > ALTO_MAX_PX) f = ALTO_MAX_PX / alto;
  return { width: Math.round(ancho * f), height: Math.round(alto * f) };
}
const texto = (t, o = {}) => new TextRun({ text: t, font: FUENTE, ...o });
const borde = { style: BorderStyle.SINGLE, size: 4, color: 'BFBFBF' };
const bordes = { top: borde, bottom: borde, left: borde, right: borde };

function tablaResumen(filas) {
  const col = [2600, ANCHO_UTIL - 2600];
  const celda = (t, i, cabecera) => new TableCell({
    width: { size: col[i], type: WidthType.DXA }, borders: bordes,
    margins: { top: 80, bottom: 80, left: 120, right: 120 },
    shading: cabecera ? { type: ShadingType.CLEAR, color: 'auto', fill: 'D9E2F3' } : undefined,
    children: [new Paragraph({ children: [texto(t, { bold: cabecera || i === 0, size: 20 })] })],
  });
  return new Table({
    width: { size: ANCHO_UTIL, type: WidthType.DXA }, columnWidths: col,
    rows: [new TableRow({ tableHeader: true, children: [celda('Actividad', 0, true), celda('Qué se comprobó', 1, true)] }),
      ...filas.map((f) => new TableRow({ children: f.map((t, i) => celda(t, i, false)) }))],
  });
}

for (const [carpeta, info] of Object.entries(SERVICIOS)) {
  const dir = path.join(RAIZ, 'evidencias', carpeta);
  const manifiesto = path.join(dir, 'evidencias.json');
  if (!existsSync(manifiesto)) { console.log(`Sin capturas en ${dir}: ejecuta antes evidencias.mjs`); continue; }
  const capturas = JSON.parse(readFileSync(manifiesto, 'utf8'));

  const cuerpo = [
    new Paragraph({ heading: HeadingLevel.TITLE, children: [texto(info.titulo)] }),
    new Paragraph({ spacing: { after: 240 }, children: [texto('Sistema de Biblioteca Universitaria (UNU) · Taller de Desarrollo · '
      + new Date().toLocaleDateString('es-PE', { day: 'numeric', month: 'long', year: 'numeric' }), { color: '595959' })] }),
    new Paragraph({ spacing: { after: 200 }, children: [texto(info.intro)] }),
    tablaResumen(info.resumen),
    new Paragraph({ spacing: { before: 200 }, children: [texto('Las capturas se toman solas con pruebas/TOMAR-EVIDENCIAS.bat (Chrome manejado por Playwright). '
      + 'Las respuestas del gateway son peticiones reales con curl al puerto 8000 (el token se muestra acortado); en las listas largas solo se muestran los dos primeros elementos.', { italics: true, size: 20, color: '595959' })] }),
  ];

  // Las capturas se tomaron en orden de tiempo; en el informe se agrupan por sección (en el orden en que aparecen)
  const secciones = [...new Set(capturas.map((c) => c.seccion))];
  const ordenadas = secciones.flatMap((sec) => capturas.filter((c) => c.seccion === sec));
  let seccion = null;
  ordenadas.forEach((c, i) => {
    if (c.seccion !== seccion) {
      seccion = c.seccion;
      cuerpo.push(new Paragraph({ heading: HeadingLevel.HEADING_1, pageBreakBefore: true, children: [texto(seccion)] }));
    }
    const img = path.join(dir, c.archivo);
    cuerpo.push(
      new Paragraph({ heading: HeadingLevel.HEADING_2, children: [texto(`Figura ${i + 1}. ${c.titulo}`)] }),
      new Paragraph({ alignment: AlignmentType.CENTER, keepNext: true, children: [new ImageRun({
        type: 'png', data: readFileSync(img), transformation: escalar(tamanoPng(img)),
        altText: { title: c.titulo, description: c.descripcion, name: c.archivo },
      })] }),
      new Paragraph({ spacing: { before: 80, after: 280 }, children: [texto(c.descripcion, { size: 21 }),
        texto(`  (captura ${c.archivo}, ${c.hora})`, { size: 18, color: '808080' })] }),
    );
  });

  const doc = new Document({
    creator: 'Taller de Desarrollo - Biblioteca UNU',
    title: info.titulo,
    styles: {
      default: { document: { run: { font: FUENTE, size: 22 } } },
      paragraphStyles: [
        { id: 'Title', name: 'Title', basedOn: 'Normal', next: 'Normal', run: { font: FUENTE, size: 44, bold: true, color: '1F3864' }, paragraph: { spacing: { before: 0, after: 120 }, keepNext: true } },
        { id: 'Heading1', name: 'Heading 1', basedOn: 'Normal', next: 'Normal', quickFormat: true, run: { font: FUENTE, size: 32, bold: true, color: '1F3864' }, paragraph: { spacing: { before: 240, after: 200 }, keepNext: true, outlineLevel: 0 } },
        { id: 'Heading2', name: 'Heading 2', basedOn: 'Normal', next: 'Normal', quickFormat: true, run: { font: FUENTE, size: 24, bold: true, color: '2F5496' }, paragraph: { spacing: { before: 200, after: 100 }, keepNext: true, outlineLevel: 1 } },
      ],
    },
    sections: [{
      properties: { page: { margin: { top: 1440, bottom: 1440, left: 1440, right: 1440 } } },
      footers: { default: new Footer({ children: [new Paragraph({ alignment: AlignmentType.CENTER, children: [
        texto(`${info.titulo} · página `, { size: 18, color: '808080' }), new TextRun({ children: [PageNumber.CURRENT], font: FUENTE, size: 18, color: '808080' }),
      ] })] }) },
      children: cuerpo,
    }],
  });
  const salida = path.join(dir, `Evidencias-${carpeta}.docx`);
  writeFileSync(salida, await Packer.toBuffer(doc));
  console.log(`${salida}  (${capturas.length} capturas)`);
}
