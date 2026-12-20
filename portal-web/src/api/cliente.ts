// fetch envuelto: agrega el token, convierte el formato común de error {status, codigo, mensaje, campos}
// en un ErrorApi tipado y aplica las reglas globales del 401 (sesión expirada) y del 503.

// CU-06 / RNF07: el texto incluye la frase literal del informe
export const MENSAJE_NO_DISPONIBLE = 'Servicio no disponible, intente nuevamente en unos minutos';
export const MENSAJE_SESION_EXPIRADA = 'Tu sesión expiró. Ingresa nuevamente.';
const MENSAJE_INESPERADO = 'Ocurrió un error inesperado. Intenta nuevamente.';

export class ErrorApi extends Error {
  readonly status: number;
  readonly codigo: string;
  /** Errores de validación por campo, por ejemplo { correo: "El correo es obligatorio" } */
  readonly campos: Record<string, string>;

  constructor(status: number, codigo: string, mensaje: string, campos: Record<string, string> = {}) {
    super(mensaje);
    this.name = 'ErrorApi';
    this.status = status;
    this.codigo = codigo;
    this.campos = campos;
  }

  get tieneCampos(): boolean {
    return Object.keys(this.campos).length > 0;
  }
}

interface CuerpoError {
  status?: number;
  codigo?: string;
  mensaje?: string;
  campos?: { campo: string; mensaje: string }[];
}

interface Configuracion {
  obtenerToken: () => string | null;
  alExpirarSesion: () => void;
}

let configuracion: Configuracion = {
  obtenerToken: () => null,
  alExpirarSesion: () => {},
};

/** La configura AuthContext al montarse */
export function configurarCliente(c: Configuracion): void {
  configuracion = c;
}

interface Opciones {
  metodo?: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE';
  cuerpo?: unknown;
  /** Petición sin sesión (login): un 401 es un error de credenciales, no una sesión expirada */
  publica?: boolean;
}

export async function pedir<T>(ruta: string, { metodo = 'GET', cuerpo, publica = false }: Opciones = {}): Promise<T> {
  const cabeceras: Record<string, string> = { Accept: 'application/json' };
  const token = publica ? null : configuracion.obtenerToken();
  if (token) cabeceras.Authorization = `Bearer ${token}`;
  if (cuerpo !== undefined) cabeceras['Content-Type'] = 'application/json';

  let respuesta: Response;
  try {
    respuesta = await fetch(ruta, {
      method: metodo,
      headers: cabeceras,
      body: cuerpo === undefined ? undefined : JSON.stringify(cuerpo),
    });
  } catch {
    throw new ErrorApi(0, 'SIN_CONEXION', 'No se pudo conectar con el servidor. Revisa tu conexión.');
  }

  if (respuesta.ok) {
    if (respuesta.status === 204) return undefined as T;
    const texto = await respuesta.text();
    return (texto ? JSON.parse(texto) : undefined) as T;
  }

  const error = await leerError(respuesta);

  if (error.status === 401 && !publica) {
    configuracion.alExpirarSesion();
    throw new ErrorApi(401, error.codigo, MENSAJE_SESION_EXPIRADA);
  }
  // 503 del backend (su mensaje dice qué servicio no respondió), o 502/504 del proxy cuando el microservicio
  // está apagado (sin cuerpo JSON: mensaje genérico)
  if (error.status === 503 && error.codigo === 'SERVICIO_NO_DISPONIBLE') throw error;
  if ([502, 503, 504].includes(error.status)) {
    throw new ErrorApi(503, 'SERVICIO_NO_DISPONIBLE', MENSAJE_NO_DISPONIBLE);
  }
  throw error;
}

async function leerError(respuesta: Response): Promise<ErrorApi> {
  let cuerpo: CuerpoError = {};
  try {
    cuerpo = (await respuesta.json()) as CuerpoError;
  } catch {
    // Respuesta sin JSON (por ejemplo, el proxy sin backend)
  }
  const campos: Record<string, string> = {};
  for (const c of cuerpo.campos ?? []) {
    if (!campos[c.campo]) campos[c.campo] = c.mensaje;
  }
  return new ErrorApi(
    cuerpo.status ?? respuesta.status,
    cuerpo.codigo ?? 'ERROR_DESCONOCIDO',
    cuerpo.mensaje ?? MENSAJE_INESPERADO,
    campos,
  );
}

/** Mensaje para mostrar de cualquier error */
export function mensajeDe(e: unknown): string {
  return e instanceof ErrorApi ? e.message : MENSAJE_INESPERADO;
}
