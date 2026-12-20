import { useState } from 'react';
import { BookMarked, History, Library, RotateCcw } from 'lucide-react';
import { obtenerMisPrestamos } from '../api/servicios';
import type { PrestamoItem } from '../api/tipos';
import { useSesion } from '../auth/AuthContext';
import { InsigniaPrestamo } from '../components/Estados';
import { Alerta, Boton, Cargando, EstadoVacio, Tabla, type Columna } from '../components/ui';
import { diasHasta, fecha, plural } from '../utils/formato';
import { useCarga } from '../utils/useCarga';
import estilos from './Pestanas.module.css';

type Pestana = 'activos' | 'historial';

/** Retraso registrado al devolver o, si sigue activo y vencido, el acumulado hasta hoy */
function diasDeRetraso(p: PrestamoItem): number {
  if (p.estado === 'ACTIVO') return Math.max(0, -diasHasta(p.fechaVencimiento));
  return p.diasRetraso;
}

// CU-03 paso 3: número, libro, fecha de préstamo, vencimiento, devolución, días de retraso y estado
const COLUMNAS: Columna<PrestamoItem>[] = [
  { clave: 'numero', titulo: 'N.º', celda: (p) => p.preCodigo },
  { clave: 'libro', titulo: 'Libro', celda: (p) => p.titulo, principal: true },
  { clave: 'prestamo', titulo: 'Fecha de préstamo', celda: (p) => fecha(p.fechaPrestamo) },
  { clave: 'vencimiento', titulo: 'Vencimiento', celda: (p) => fecha(p.fechaVencimiento) },
  { clave: 'devolucion', titulo: 'Devolución', celda: (p) => (p.fechaDevolucion ? fecha(p.fechaDevolucion) : '—') },
  {
    clave: 'retraso',
    titulo: 'Días de retraso',
    alinear: 'derecha',
    celda: (p) => {
      const dias = diasDeRetraso(p);
      return dias > 0 ? <span className={estilos.retraso}>{plural(dias, 'día', 'días')}</span> : '—';
    },
  },
  { clave: 'estado', titulo: 'Estado', celda: (p) => <InsigniaPrestamo prestamo={p} /> },
];

export default function MisPrestamos() {
  const { usuario } = useSesion();
  const [pestana, setPestana] = useState<Pestana>('activos');
  const { datos, error, cargando, recargar } = useCarga(() => obtenerMisPrestamos(usuario.usuCodigo), [usuario.usuCodigo]);

  const activos = datos?.prestamos.filter((p) => p.estado === 'ACTIVO') ?? [];
  const historial = datos?.prestamos.filter((p) => p.estado !== 'ACTIVO') ?? [];
  const filas = pestana === 'activos' ? activos : historial;

  return (
    <div className={estilos.pagina}>
      <div className={estilos.pestanas} role="tablist" aria-label="Préstamos">
        <button
          type="button"
          role="tab"
          id="pestana-activos"
          aria-selected={pestana === 'activos'}
          aria-controls="panel-prestamos"
          className={estilos.pestana}
          onClick={() => setPestana('activos')}
        >
          <BookMarked aria-hidden="true" /> Activos
          {datos && <span className={estilos.contador}>{activos.length}</span>}
        </button>
        <button
          type="button"
          role="tab"
          id="pestana-historial"
          aria-selected={pestana === 'historial'}
          aria-controls="panel-prestamos"
          className={estilos.pestana}
          onClick={() => setPestana('historial')}
        >
          <History aria-hidden="true" /> Historial
          {datos && <span className={estilos.contador}>{historial.length}</span>}
        </button>
      </div>

      <div role="tabpanel" id="panel-prestamos" aria-labelledby={`pestana-${pestana}`}>
        {cargando && !datos && <Cargando tipo="filas" cantidad={3} etiqueta="Cargando tus préstamos…" />}

        {error && (
          <Alerta
            tipo="error"
            titulo="No pudimos cargar tus préstamos"
            accion={<Boton variante="secundario" tamano="sm" icono={<RotateCcw aria-hidden="true" />} onClick={recargar}>Reintentar</Boton>}
          >
            {error}
          </Alerta>
        )}

        {datos && filas.length === 0 && (
          pestana === 'activos' ? (
            <EstadoVacio
              icono={<BookMarked />}
              titulo="No tienes préstamos activos"
              mensaje="Busca un libro en el catálogo y resérvalo para recogerlo en la biblioteca."
              accion={<Boton a="/catalogo" icono={<Library aria-hidden="true" />}>Ir al catálogo</Boton>}
            />
          ) : (
            <EstadoVacio icono={<History />} titulo="Aún no tienes historial" mensaje="Aquí verás los libros que ya devolviste." />
          )
        )}

        {datos && filas.length > 0 && (
          <Tabla
            descripcion={pestana === 'activos' ? 'Préstamos activos' : 'Historial de préstamos'}
            columnas={COLUMNAS}
            filas={filas}
            claveFila={(p) => p.preCodigo}
          />
        )}
      </div>
    </div>
  );
}
