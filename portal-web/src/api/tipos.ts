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
// Un solo flujo: el lector solicita (SOLICITADO) -> lo recoge (ACTIVO) -> lo devuelve (DEVUELTO*).
// Si no lo recoge en 48 h queda EXPIRADO; si lo cancela, CANCELADO.
export type EstadoPrestamo = 'SOLICITADO' | 'ACTIVO' | 'DEVUELTO' | 'DEVUELTO_CON_RETRASO' | 'CANCELADO' | 'EXPIRADO';

export interface PrestamoItem {
  preCodigo: number;
  codigoRecojo: string | null; // R-000123 (null en préstamos antiguos hechos en el mostrador)
  libCodigo: number;
  titulo: string;
  estado: EstadoPrestamo;
  fechaSolicitud: string; // LocalDateTime
  fechaLimiteRecojo: string | null;
  fechaPrestamo: string | null; // al recogerlo
  fechaVencimiento: string | null; // LocalDate, al recogerlo
  fechaDevolucion: string | null;
  diasRetraso: number;
  vencido: boolean;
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
  solicitudesPendientes: number;
  limite: number; // RN01: activos + solicitudes pendientes < limite
  prestamosVencidos: number;
  habilitadoDesde: string | null; // null si no tiene sanción vigente
  prestamos: PrestamoItem[];
  sanciones: SancionItem[];
}

// ms-prestamos: GET /api/prestamos/lector/{codigo} (mostrador)
export interface Atencion {
  lector: Usuario;
  situacion: MisPrestamos;
}

// ms-usuarios: GET /api/usuarios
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
// ms-usuarios: POST /api/auth/registro y /reenviar-codigo (fase 3: autorregistro validado contra el padrón)
export interface RegistroRespuesta {
  codigoUniversitario: string;
  /** Correo institucional enmascarado: an***@unu.edu.pe */
  correo: string;
  minutosVigencia: number;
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

// ms-prestamos: POST /api/prestamos/{id}/entrega, PUT /api/prestamos/{id}/devolucion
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
  codigoUniversitario: string | null;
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

// ms-prestamos: GET /api/prestamos/recojo/{codigo}
export interface RecojoDetalle {
  preCodigo: number;
  codigoRecojo: string;
  estado: EstadoPrestamo;
  fechaLimiteRecojo: string;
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

// ms-prestamos: POST /api/prestamos (el lector solicita)
export interface SolicitudCreada {
  preCodigo: number;
  codigoRecojo: string;
  libCodigo: number;
  tituloLibro: string;
  ubicacion: string;
  fechaSolicitud: string;
  fechaLimiteRecojo: string;
  estado: EstadoPrestamo;
}
