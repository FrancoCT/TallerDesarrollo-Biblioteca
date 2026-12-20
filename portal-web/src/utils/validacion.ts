// Validaciones del portal: mismas reglas que los DTO del backend (se revisan antes de llamar)

/** ISBN-13 con dígito verificador (pesos 1 y 3 alternados, igual que IsbnUtil de ms-libros) */
export function esIsbn13Valido(isbn: string): boolean {
  if (!/^\d{13}$/.test(isbn)) return false;
  const suma = isbn
    .slice(0, 12)
    .split('')
    .reduce((acc, d, i) => acc + Number(d) * (i % 2 === 0 ? 1 : 3), 0);
  return (10 - (suma % 10)) % 10 === Number(isbn[12]);
}

export function errorIsbn(isbn: string): string | undefined {
  if (!isbn) return 'El ISBN es obligatorio';
  if (!/^\d{13}$/.test(isbn)) return 'El ISBN debe tener exactamente 13 dígitos';
  if (!esIsbn13Valido(isbn)) return 'ISBN inválido: el dígito verificador no coincide';
  return undefined;
}

export const esCodigoUniversitario = (v: string) => /^\d{10}$/.test(v);
export const esDni = (v: string) => /^\d{8}$/.test(v);
export const esCodigoReserva = (v: string) => /^R-\d{6}$/.test(v);

/** Solo dígitos, hasta n caracteres (para campos numéricos mientras se escribe) */
export const soloDigitos = (v: string, n: number) => v.replace(/\D/g, '').slice(0, n);

// Autoservicio de la cuenta (fase 3): mismas reglas que RegistroRequest / RestablecerRequest de ms-usuarios
export const esCodigoVerificacion = (v: string) => /^\d{6}$/.test(v);

export function errorContrasena(v: string): string | undefined {
  if (!v) return 'La contraseña es obligatoria';
  if (!/^(?=.*[A-Za-z])(?=.*\d).{8,72}$/.test(v)) {
    return 'Entre 8 y 72 caracteres, con al menos una letra y un número';
  }
  return undefined;
}
