// Tipos de las respuestas del backend (mismos nombres de campo que los DTO de Java)

export type Rol = 'ALUMNO' | 'DOCENTE' | 'BIBLIOTECARIO';

// ms-usuarios: POST /api/auth/login
export interface LoginResponse {
  token: string;
  tipoToken: string;
  expiraEnSegundos: number;
  usuCodigo: number;
  nombre: string;
  rol: Rol;
  debeCambiarPassword: boolean;
}

// ms-libros: GET /api/libros
export interface Pagina<T> {
  contenido: T[];
  pagina: number;
  tamanio: number;
  totalElementos: number;
  totalPaginas: number;
}

export interface LibroCatalogo {
  libCodigo: number;
  isbn: string;
  titulo: string;
  autor: string;
  editorial: string;
  anio: number;
  catCodigo: number;
  categoria: string;
  ubicacion: string;
  stockTotal: number;
  stockDisponible: number;
  disponibles: string; // "1 de 3"
  estado: boolean;
}

// ms-libros: GET /api/categorias
export interface Categoria {
  catCodigo: number;
  nombre: string;
  descripcion: string | null;
  estado: boolean;
}

// ms-prestamos: GET /api/prestamos/usuario/{id}
export type EstadoPrestamo = 'ACTIVO' | 'DEVUELTO' | 'DEVUELTO_CON_RETRASO';
export type EstadoReserva = 'PENDIENTE' | 'ENTREGADA' | 'CANCELADA' | 'VENCIDA';

export interface PrestamoItem {
  preCodigo: number;
  libCodigo: number;
  titulo: string;
  fechaPrestamo: string; // LocalDateTime
  fechaVencimiento: string; // LocalDate
  fechaDevolucion: string | null;
  diasRetraso: number;
  estado: EstadoPrestamo;
  vencido: boolean;
}

export interface ReservaItem {
  resCodigo: number;
  numero: string; // R-000123
  libCodigo: number;
  titulo: string;
  fechaReserva: string;
  fechaLimite: string;
  estado: EstadoReserva;
}

export interface SancionItem {
  sanCodigo: number;
  preCodigo: number;
  fechaInicio: string;
  fechaFin: string;
  motivo: string;
  vigente: boolean;
}

export interface MisPrestamos {
  usuCodigo: number;
  lector: string;
  tipo: string;
  prestamosActivos: number;
  limite: number;
  reservasPendientes: number;
  prestamosVencidos: number;
  habilitadoDesde: string | null; // null si no tiene sanción vigente
  prestamos: PrestamoItem[];
  reservas: ReservaItem[];
  sanciones: SancionItem[];
}

// ms-usuarios: GET /api/usuarios, /codigo/{c}, /{id}
export type TipoUsuario = Rol;

export interface Usuario {
  usuCodigo: number;
  codigoUniversitario: string;
  dni: string;
  nombres: string;
  apellidos: string;
  correo: string;
  tipo: TipoUsuario;
  estado: boolean;
}

// ms-usuarios: POST/PUT /api/usuarios
export interface UsuarioRequest {
  codigoUniversitario: string;
  dni: string;
  nombres: string;
  apellidos: string;
  correo: string;
  tipo: TipoUsuario;
}

// ms-usuarios: POST /api/usuarios (la contraseña inicial llega una sola vez)
export interface UsuarioCreado {
  usuario: Usuario;
  passwordInicial: string;
}

// ms-usuarios: POST /api/usuarios/{id}/restablecer-password (P4; la contraseña llega una sola vez)
export interface PasswordRestablecida {
  usuCodigo: number;
  passwordTemporal: string;
  cuentaDesbloqueada: boolean;
}

// ms-libros: POST/PUT /api/libros
export interface LibroRequest {
  isbn: string;
  titulo: string;
  autor: string;
  editorial: string | null;
  anio: number;
  catCodigo: number;
  stockTotal: number;
  ubicacion: string | null;
}

// ms-libros: GET /api/libros/isbn/{isbn} (contrato con ms-prestamos; incluye libros dados de baja)
export interface LibroContrato {
  libCodigo: number;
  isbn: string;
  titulo: string;
  autor: string;
  ubicacion: string;
  stockTotal: number;
  stockDisponible: number;
  estado: boolean;
}

// ms-libros: POST/PUT /api/categorias
export interface CategoriaRequest {
  nombre: string;
  descripcion: string | null;
}

// ms-prestamos: POST /api/prestamos, PUT /{id}/devolucion, POST /api/reservas/{id}/entrega
export interface Comprobante {
  preCodigo: number;
  usuCodigo: number;
  lector: string;
  libCodigo: number;
  tituloLibro: string;
  fechaPrestamo: string;
  fechaVencimiento: string;
  fechaDevolucion: string | null;
  diasRetraso: number;
  estado: EstadoPrestamo;
  habilitadoDesde: string | null; // solo si se generó sanción (RN07)
}

// ms-prestamos: GET /api/prestamos/vencidos
export interface Vencido {
  preCodigo: number;
  usuCodigo: number;
  lector: string;
  correo: string;
  libCodigo: number;
  titulo: string;
  fechaVencimiento: string;
  diasAtraso: number;
}

// ms-prestamos: GET /api/prestamos/reportes/mas-prestados
export interface MasPrestado {
  libCodigo: number;
  titulo: string;
  veces: number;
}

// ms-prestamos: GET /api/reservas/codigo/{codigo}
export interface ReservaDetalle {
  resCodigo: number;
  numero: string;
  estado: EstadoReserva;
  fechaLimite: string;
  vigente: boolean;
  usuCodigo: number;
  nombres: string;
  apellidos: string;
  codigoUniversitario: string;
  dni: string;
  libCodigo: number;
  tituloLibro: string;
  ubicacion: string;
}

// ms-prestamos: POST /api/reservas
export interface ReservaCreada {
  resCodigo: number;
  numero: string;
  libCodigo: number;
  tituloLibro: string;
  ubicacion: string;
  fechaReserva: string;
  fechaLimite: string;
  estado: EstadoReserva;
}
