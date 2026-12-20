// Lectura del JWT HS256 de ms-usuarios sin librerías. Solo se lee el contenido:
// la firma la verifican los microservicios en cada petición.
import type { Rol } from '../api/tipos';

export interface Usuario {
  usuCodigo: number;
  rol: Rol;
  nombre: string;
  codigoUniversitario: string;
}

interface Contenido {
  sub?: string;
  rol?: Rol;
  nombre?: string;
  codigoUniversitario?: string;
  exp?: number;
}

function decodificar(token: string): Contenido | null {
  const partes = token.split('.');
  if (partes.length !== 3) return null;
  try {
    const base64 = partes[1].replace(/-/g, '+').replace(/_/g, '/');
    const relleno = base64.padEnd(base64.length + ((4 - (base64.length % 4)) % 4), '=');
    const bytes = Uint8Array.from(atob(relleno), (c) => c.charCodeAt(0));
    // TextDecoder: los nombres traen tildes (UTF-8)
    return JSON.parse(new TextDecoder().decode(bytes)) as Contenido;
  } catch {
    return null;
  }
}

/** Usuario del token, o null si el token no es válido o ya venció */
export function leerUsuario(token: string): Usuario | null {
  const c = decodificar(token);
  if (!c?.sub || !c.rol) return null;
  if (c.exp !== undefined && c.exp * 1000 <= Date.now()) return null;
  return {
    usuCodigo: Number(c.sub),
    rol: c.rol,
    nombre: c.nombre ?? '',
    codigoUniversitario: c.codigoUniversitario ?? '',
  };
}

/** sub del token aunque ya haya vencido (para reconocer al dueño de una sesión expirada) */
export function leerSub(token: string): number | null {
  const sub = Number(decodificar(token)?.sub);
  return Number.isInteger(sub) && sub > 0 ? sub : null;
}
