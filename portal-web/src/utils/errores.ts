import { ErrorApi, mensajeDe } from '../api/cliente';

export type Errores<C extends string> = Partial<Record<C, string>>;

/**
 * Reparte un error del backend: los `campos` de Bean Validation y los códigos que corresponden a un campo
 * (por ejemplo ISBN_DUPLICADO → isbn) van debajo de su input; el resto queda como mensaje general.
 */
export function repartirError<C extends string>(
  e: unknown,
  campos: readonly C[],
  porCodigo: Partial<Record<string, C>> = {},
): { campos: Errores<C>; general: string | null } {
  if (!(e instanceof ErrorApi)) return { campos: {}, general: mensajeDe(e) };
  const resultado: Errores<C> = {};
  for (const [campo, mensaje] of Object.entries(e.campos)) {
    if ((campos as readonly string[]).includes(campo)) resultado[campo as C] = mensaje;
  }
  const destino = porCodigo[e.codigo];
  if (destino) resultado[destino] = e.message;
  // Si nada cayó en un campo del formulario, se muestra el mensaje general del backend
  return { campos: resultado, general: Object.keys(resultado).length > 0 ? null : e.message };
}

export const hayErrores = (e: Record<string, string | undefined>) => Object.values(e).some(Boolean);
