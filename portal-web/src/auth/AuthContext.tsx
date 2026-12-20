// Sesión del portal: el token se guarda en sessionStorage (se borra al cerrar la pestaña)
import { createContext, useCallback, useContext, useMemo, useRef, useState, type ReactNode } from 'react';
import { configurarCliente, MENSAJE_SESION_EXPIRADA } from '../api/cliente';
import type { LoginResponse, Rol } from '../api/tipos';
import { leerSub, leerUsuario, type Usuario } from './jwt';

const CLAVE_TOKEN = 'biblioteca.token';
const CLAVE_DEBE_CAMBIAR = 'biblioteca.debeCambiarPassword';
/** Página donde expiró la sesión y el sub de su dueño: { sub, ruta } */
const CLAVE_RETORNO = 'biblioteca.retorno';

// Mismas rutas que App.tsx: sirven para validar la página de retorno
const RUTAS_LECTOR = ['/inicio', '/catalogo', '/mis-prestamos', '/mis-reservas'];
const RUTAS_BIBLIOTECARIO = [
  '/panel',
  '/mostrador',
  '/vencidos',
  '/gestion/libros',
  '/gestion/categorias',
  '/gestion/usuarios',
  '/gestion/lectores',
  '/reportes',
];
const RUTAS_COMUNES = ['/cambiar-contrasena'];

export interface Sesion {
  token: string;
  usuario: Usuario;
  debeCambiarPassword: boolean;
}

interface ValorAuth {
  sesion: Sesion | null;
  /** Aviso para la pantalla de ingreso (por ejemplo, "Tu sesión expiró") */
  aviso: string | null;
  /** Guarda la sesión y devuelve la página de destino, o null si el token no es válido */
  iniciar: (respuesta: LoginResponse) => string | null;
  /** Cierre voluntario: no queda nada de la sesión anterior en sessionStorage */
  cerrar: () => void;
  marcarContrasenaCambiada: () => void;
  limpiarAviso: () => void;
}

const AuthContext = createContext<ValorAuth | null>(null);

function leer(clave: string): string | null {
  try {
    return sessionStorage.getItem(clave);
  } catch {
    return null;
  }
}

function escribir(clave: string, valor: string | null): void {
  try {
    if (valor === null) sessionStorage.removeItem(clave);
    else sessionStorage.setItem(clave, valor);
  } catch {
    // Sin sessionStorage (modo privado estricto): la sesión vive solo en memoria
  }
}

function limpiarTodo(): void {
  try {
    sessionStorage.clear();
  } catch {
    // Sin sessionStorage: no hay nada que borrar
  }
}

/** Sesión expirada: se borra todo y se recuerda la página actual, solo para el mismo usuario */
function guardarRetorno(sub: number): void {
  limpiarTodo();
  escribir(CLAVE_RETORNO, JSON.stringify({ sub, ruta: window.location.pathname + window.location.search }));
}

/** Lee y borra la página de retorno; vale solo si es del mismo usuario y su rol puede abrirla */
function tomarRetorno(usuario: Usuario): string | null {
  const texto = leer(CLAVE_RETORNO);
  escribir(CLAVE_RETORNO, null);
  if (!texto) return null;
  try {
    const { sub, ruta } = JSON.parse(texto) as { sub?: number; ruta?: string };
    return sub === usuario.usuCodigo && typeof ruta === 'string' && rutaPermitida(ruta, usuario.rol) ? ruta : null;
  } catch {
    return null;
  }
}

function sesionGuardada(): Sesion | null {
  const token = leer(CLAVE_TOKEN);
  const usuario = token ? leerUsuario(token) : null;
  if (!token || !usuario) {
    // Token vencido al recargar: también es una sesión expirada
    const sub = token ? leerSub(token) : null;
    if (sub !== null) {
      guardarRetorno(sub);
    } else {
      escribir(CLAVE_TOKEN, null);
      escribir(CLAVE_DEBE_CAMBIAR, null);
    }
    return null;
  }
  return { token, usuario, debeCambiarPassword: leer(CLAVE_DEBE_CAMBIAR) === 'true' };
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [sesion, setSesion] = useState<Sesion | null>(sesionGuardada);
  const [aviso, setAviso] = useState<string | null>(null);
  const tokenActual = useRef<string | null>(sesion?.token ?? null);
  tokenActual.current = sesion?.token ?? null;
  const subActual = useRef<number | null>(sesion?.usuario.usuCodigo ?? null);
  subActual.current = sesion?.usuario.usuCodigo ?? null;

  const cerrar = useCallback(() => {
    limpiarTodo();
    tokenActual.current = null;
    subActual.current = null;
    setSesion(null);
    setAviso(null);
  }, []);

  // 401: varias peticiones pueden fallar a la vez; solo la primera (aún con sub) guarda el retorno
  const expirar = useCallback(() => {
    if (subActual.current !== null) guardarRetorno(subActual.current);
    tokenActual.current = null;
    subActual.current = null;
    setSesion(null);
    setAviso(MENSAJE_SESION_EXPIRADA);
  }, []);

  // En el render y no en un efecto: los efectos de los hijos corren antes que los del proveedor, y la
  // primera petición de una página recién cargada saldría sin token (401 → sesión cerrada)
  configurarCliente({
    obtenerToken: () => tokenActual.current,
    alExpirarSesion: expirar,
  });

  const iniciar = useCallback((r: LoginResponse): string | null => {
    const usuario = leerUsuario(r.token);
    if (!usuario) return null;
    const retorno = tomarRetorno(usuario);
    const nueva: Sesion = { token: r.token, usuario, debeCambiarPassword: r.debeCambiarPassword };
    escribir(CLAVE_TOKEN, r.token);
    escribir(CLAVE_DEBE_CAMBIAR, String(r.debeCambiarPassword));
    tokenActual.current = r.token;
    subActual.current = usuario.usuCodigo;
    setSesion(nueva);
    setAviso(null);
    if (r.debeCambiarPassword) return '/cambiar-contrasena';
    return retorno ?? rutaInicio(usuario.rol);
  }, []);

  const marcarContrasenaCambiada = useCallback(() => {
    escribir(CLAVE_DEBE_CAMBIAR, 'false');
    setSesion((s) => (s ? { ...s, debeCambiarPassword: false } : s));
  }, []);

  const limpiarAviso = useCallback(() => setAviso(null), []);

  const valor = useMemo(
    () => ({ sesion, aviso, iniciar, cerrar, marcarContrasenaCambiada, limpiarAviso }),
    [sesion, aviso, iniciar, cerrar, marcarContrasenaCambiada, limpiarAviso],
  );

  return <AuthContext.Provider value={valor}>{children}</AuthContext.Provider>;
}

export function useAuth(): ValorAuth {
  const valor = useContext(AuthContext);
  if (!valor) throw new Error('useAuth debe usarse dentro de AuthProvider');
  return valor;
}

/** Sesión obligatoria: para usar dentro de rutas protegidas */
export function useSesion(): Sesion {
  const { sesion } = useAuth();
  if (!sesion) throw new Error('useSesion requiere una sesión iniciada');
  return sesion;
}

export const esLector = (rol: Rol) => rol === 'ALUMNO' || rol === 'DOCENTE';

/** Página de inicio según el rol */
export const rutaInicio = (rol: Rol) => (esLector(rol) ? '/inicio' : '/panel');

/** ¿El rol puede abrir esta ruta? (sin contar ?consulta ni #ancla) */
export function rutaPermitida(ruta: string, rol: Rol): boolean {
  const camino = ruta.split(/[?#]/)[0];
  const propias = esLector(rol) ? RUTAS_LECTOR : RUTAS_BIBLIOTECARIO;
  return propias.includes(camino) || RUTAS_COMUNES.includes(camino);
}
