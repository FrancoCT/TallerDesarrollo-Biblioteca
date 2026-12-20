// Endpoints que usa el portal: solo los que existen en el backend (ver la tabla en CLAUDE.md)
import { pedir } from './cliente';
import type {
  Categoria, CategoriaRequest, Comprobante, LibroCatalogo, LibroContrato, LibroRequest, LoginResponse, MasPrestado,
  MisPrestamos, Pagina, RegistroRespuesta, ReservaCreada, ReservaDetalle, ReservaItem, TipoUsuario, Usuario, Vencido,
} from './tipos';

// ---------- ms-usuarios ----------
export const ingresar = (correo: string, password: string) =>
  pedir<LoginResponse>('/api/auth/login', { metodo: 'POST', cuerpo: { correo, password }, publica: true });

// Autoservicio de la cuenta (fase 3): registro con código al correo institucional y recuperación
export const registrarme = (codigoUniversitario: string, dni: string, password: string) =>
  pedir<RegistroRespuesta>('/api/auth/registro', { metodo: 'POST', cuerpo: { codigoUniversitario, dni, password }, publica: true });

export const verificarCuenta = (codigoUniversitario: string, codigo: string) =>
  pedir<LoginResponse>('/api/auth/verificar', { metodo: 'POST', cuerpo: { codigoUniversitario, codigo }, publica: true });

export const reenviarCodigo = (codigoUniversitario: string) =>
  pedir<RegistroRespuesta>('/api/auth/reenviar-codigo', { metodo: 'POST', cuerpo: { codigoUniversitario }, publica: true });

export const pedirRecuperacion = (correo: string) =>
  pedir<{ mensaje: string }>('/api/auth/recuperar', { metodo: 'POST', cuerpo: { correo }, publica: true });

// Bibliotecario dado de alta por otro: crea su contraseña con el código de su correo e inicia sesión
export const activarCuenta = (codigoUniversitario: string, codigo: string, password: string) =>
  pedir<LoginResponse>('/api/auth/activar', { metodo: 'POST', cuerpo: { codigoUniversitario, codigo, password }, publica: true });

export const restablecerContrasena = (correo: string, codigo: string, passwordNueva: string) =>
  pedir<void>('/api/auth/restablecer', { metodo: 'POST', cuerpo: { correo, codigo, passwordNueva }, publica: true });

export const cambiarContrasena = (usuCodigo: number, passwordActual: string, passwordNueva: string) =>
  pedir<void>(`/api/usuarios/${usuCodigo}/password`, { metodo: 'PATCH', cuerpo: { passwordActual, passwordNueva } });

export const obtenerUsuarioPorCodigo = (codigo: string) =>
  pedir<Usuario>(`/api/usuarios/codigo/${encodeURIComponent(codigo)}`);

export const obtenerUsuario = (usuCodigo: number) => pedir<Usuario>(`/api/usuarios/${usuCodigo}`);

export function listarUsuarios(tipo: TipoUsuario | null, q: string) {
  const params = new URLSearchParams();
  if (tipo) params.set('tipo', tipo);
  if (q) params.set('q', q);
  const consulta = params.toString();
  return pedir<Usuario[]>(`/api/usuarios${consulta ? `?${consulta}` : ''}`);
}

// Alta de un bibliotecario del padrón de personal (solo su código); recibe un código para activar su cuenta
export const altaBibliotecario = (codigo: string) =>
  pedir<RegistroRespuesta>('/api/usuarios/bibliotecarios', { metodo: 'POST', cuerpo: { codigo } });

export const cambiarEstadoUsuario = (usuCodigo: number, activo: boolean) =>
  pedir<Usuario>(`/api/usuarios/${usuCodigo}/estado`, { metodo: 'PATCH', cuerpo: { activo } });


// ---------- ms-libros ----------
export function buscarLibros(q: string, categoria: number | null, pagina: number) {
  const params = new URLSearchParams({ page: String(pagina) });
  if (q) params.set('q', q);
  if (categoria !== null) params.set('categoria', String(categoria));
  return pedir<Pagina<LibroCatalogo>>(`/api/libros?${params}`);
}

export const obtenerLibroPorIsbn = (isbn: string) => pedir<LibroContrato>(`/api/libros/isbn/${isbn}`);

export const registrarLibro = (datos: LibroRequest) =>
  pedir<LibroCatalogo>('/api/libros', { metodo: 'POST', cuerpo: datos });

export const actualizarLibro = (libCodigo: number, datos: LibroRequest) =>
  pedir<LibroCatalogo>(`/api/libros/${libCodigo}`, { metodo: 'PUT', cuerpo: datos });

export const cambiarEstadoLibro = (libCodigo: number, activo: boolean) =>
  pedir<LibroCatalogo>(`/api/libros/${libCodigo}/estado`, { metodo: 'PATCH', cuerpo: { activo } });

export const listarCategorias = (soloActivas = true) =>
  pedir<Categoria[]>(`/api/categorias?soloActivas=${soloActivas}`);

export const registrarCategoria = (datos: CategoriaRequest) =>
  pedir<Categoria>('/api/categorias', { metodo: 'POST', cuerpo: datos });

export const actualizarCategoria = (catCodigo: number, datos: CategoriaRequest) =>
  pedir<Categoria>(`/api/categorias/${catCodigo}`, { metodo: 'PUT', cuerpo: datos });

export const cambiarEstadoCategoria = (catCodigo: number, activo: boolean) =>
  pedir<Categoria>(`/api/categorias/${catCodigo}/estado`, { metodo: 'PATCH', cuerpo: { activo } });

// ---------- ms-prestamos ----------
export const obtenerMisPrestamos = (usuCodigo: number) => pedir<MisPrestamos>(`/api/prestamos/usuario/${usuCodigo}`);

export const registrarPrestamo = (codigoUniversitario: string, isbn: string) =>
  pedir<Comprobante>('/api/prestamos', { metodo: 'POST', cuerpo: { codigoUniversitario, isbn } });

export const registrarDevolucion = (preCodigo: number) =>
  pedir<Comprobante>(`/api/prestamos/${preCodigo}/devolucion`, { metodo: 'PUT' });

export const listarVencidos = () => pedir<Vencido[]>('/api/prestamos/vencidos');

export const masPrestados = (desde: string, hasta: string) =>
  pedir<MasPrestado[]>(`/api/prestamos/reportes/mas-prestados?desde=${desde}&hasta=${hasta}`);

export const reservar = (isbn: string) => pedir<ReservaCreada>('/api/reservas', { metodo: 'POST', cuerpo: { isbn } });

export const obtenerMisReservas = () => pedir<ReservaItem[]>('/api/reservas/mias');

export const cancelarReserva = (resCodigo: number) =>
  pedir<void>(`/api/reservas/${resCodigo}/cancelar`, { metodo: 'PATCH' });

export const buscarReserva = (numero: string) => pedir<ReservaDetalle>(`/api/reservas/codigo/${numero}`);

export const entregarReserva = (resCodigo: number, documento: string) =>
  pedir<Comprobante>(`/api/reservas/${resCodigo}/entrega`, { metodo: 'POST', cuerpo: { documento } });
