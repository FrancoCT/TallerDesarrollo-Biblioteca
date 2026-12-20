// Fechas y textos con el formato de Perú (es-PE), en la hora de Lima
import type { Rol } from '../api/tipos';

export const ZONA = 'America/Lima';

/**
 * El backend envía fechas sin zona ("2026-11-06" o "2026-11-06T10:30:00") que ya son hora de Lima.
 * Se leen como hora "de reloj" y se muestran tal cual, sin convertir de zona.
 */
export function aFecha(valor: string): Date {
  if (/^\d{4}-\d{2}-\d{2}$/.test(valor)) {
    const [a, m, d] = valor.split('-').map(Number);
    return new Date(a, m - 1, d);
  }
  return new Date(valor);
}

const FORMATO_FECHA = new Intl.DateTimeFormat('es-PE', { day: '2-digit', month: '2-digit', year: 'numeric' });
const FORMATO_FECHA_HORA = new Intl.DateTimeFormat('es-PE', {
  day: '2-digit', month: '2-digit', year: 'numeric', hour: '2-digit', minute: '2-digit', hour12: true,
});
// Para el instante actual sí se aplica la zona de Lima
const FORMATO_HOY_LARGO = new Intl.DateTimeFormat('es-PE', { weekday: 'long', day: 'numeric', month: 'long', year: 'numeric', timeZone: ZONA });
const PARTES_LIMA = new Intl.DateTimeFormat('en-CA', { year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', hour12: false, timeZone: ZONA });

export const fecha = (valor: string) => FORMATO_FECHA.format(aFecha(valor));
export const fechaHora = (valor: string) => FORMATO_FECHA_HORA.format(aFecha(valor));

/** "sábado, 1 de noviembre de 2026" (hoy en Lima) */
export const hoyLargo = () => FORMATO_HOY_LARGO.format(new Date());

function partesLima(instante = new Date()) {
  const p = Object.fromEntries(PARTES_LIMA.formatToParts(instante).map((x) => [x.type, x.value]));
  return { fecha: `${p.year}-${p.month}-${p.day}`, hora: Number(p.hour) % 24 };
}

/** Fecha de hoy en Lima como "AAAA-MM-DD" */
export const hoyLima = () => partesLima().fecha;

/** "AAAA-MM-DD" de hoy en Lima menos n días */
export function haceDias(n: number): string {
  const [a, m, d] = hoyLima().split('-').map(Number);
  const f = new Date(a, m - 1, d - n);
  return `${f.getFullYear()}-${String(f.getMonth() + 1).padStart(2, '0')}-${String(f.getDate()).padStart(2, '0')}`;
}

/** Buenos días / Buenas tardes / Buenas noches según la hora de Lima */
export function saludo(): string {
  const { hora } = partesLima();
  if (hora >= 5 && hora < 12) return 'Buenos días';
  if (hora >= 12 && hora < 19) return 'Buenas tardes';
  return 'Buenas noches';
}

/** Días desde hoy (Lima) hasta la fecha; negativo si ya pasó */
export function diasHasta(valor: string): number {
  const objetivo = aFecha(valor.slice(0, 10));
  const hoy = aFecha(hoyLima());
  return Math.round((objetivo.getTime() - hoy.getTime()) / 86_400_000);
}

export function primerNombre(nombreCompleto: string): string {
  return nombreCompleto.trim().split(/\s+/)[0] ?? '';
}

export function iniciales(texto: string, cantidad = 2): string {
  return texto
    .trim()
    .split(/\s+/)
    .filter((p) => /\p{L}/u.test(p))
    .slice(0, cantidad)
    .map((p) => p.charAt(0).toLocaleUpperCase('es-PE'))
    .join('');
}

const ROLES: Record<Rol, string> = { ALUMNO: 'Alumno', DOCENTE: 'Docente', BIBLIOTECARIO: 'Bibliotecario' };
export const etiquetaRol = (rol: Rol) => ROLES[rol];

export const plural = (n: number, singular: string, varios: string) => `${n} ${n === 1 ? singular : varios}`;
