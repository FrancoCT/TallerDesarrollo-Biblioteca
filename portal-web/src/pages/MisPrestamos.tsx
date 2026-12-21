import { useState, type ReactNode } from 'react';
import { BookMarked, BookmarkX, Clock, History, Library, RotateCcw } from 'lucide-react';
import { mensajeDe } from '../api/cliente';
import { cancelarSolicitud, obtenerMisPrestamos } from '../api/servicios';
import type { PrestamoItem } from '../api/tipos';
import { useSesion } from '../auth/AuthContext';
import { InsigniaPrestamo } from '../components/Estados';
import { Alerta, Boton, Cargando, EstadoVacio, Modal, Tabla, type Columna } from '../components/ui';
import { diasHasta, fecha, fechaHora, plural } from '../utils/formato';
import { useCarga } from '../utils/useCarga';
import estilos from './Pestanas.module.css';

// Un solo flujo: lo que solicitaste (por recoger), lo que tienes (activos) y lo que ya terminó (historial)
type Pestana = 'por-recoger' | 'activos' | 'historial';

/** Retraso registrado al devolver o, si sigue activo y vencido, el acumulado hasta hoy */
function diasDeRetraso(p: PrestamoItem): number {
  if (p.estado === 'ACTIVO' && p.fechaVencimiento) return Math.max(0, -diasHasta(p.fechaVencimiento));
  return p.diasRetraso;
}

const codigo = (p: PrestamoItem) => (p.codigoRecojo ? <span className={estilos.codigo}>{p.codigoRecojo}</span> : `N.º ${p.preCodigo}`);

// CU-03 paso 3: número, libro, fecha de préstamo, vencimiento, devolución, días de retraso y estado
const COLUMNAS_PRESTAMO: Columna<PrestamoItem>[] = [
  { clave: 'codigo', titulo: 'Código', celda: codigo },
  { clave: 'libro', titulo: 'Libro', celda: (p) => p.titulo, principal: true },
  { clave: 'prestamo', titulo: 'Recogido el', celda: (p) => (p.fechaPrestamo ? fecha(p.fechaPrestamo) : '—') },
  { clave: 'vencimiento', titulo: 'Vencimiento', celda: (p) => (p.fechaVencimiento ? fecha(p.fechaVencimiento) : '—') },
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

  const [aCancelar, setACancelar] = useState<PrestamoItem | null>(null);
  const [cancelando, setCancelando] = useState(false);
  const [errorCancelar, setErrorCancelar] = useState<string | null>(null);
  const [cancelada, setCancelada] = useState<string | null>(null);

  const porRecoger = datos?.prestamos.filter((p) => p.estado === 'SOLICITADO') ?? [];
  const activos = datos?.prestamos.filter((p) => p.estado === 'ACTIVO') ?? [];
  const historial = datos?.prestamos.filter((p) => p.estado !== 'ACTIVO' && p.estado !== 'SOLICITADO') ?? [];

  async function confirmarCancelacion() {
    if (!aCancelar) return;
    setCancelando(true);
    setErrorCancelar(null);
    try {
      await cancelarSolicitud(aCancelar.preCodigo);
      setCancelada(aCancelar.codigoRecojo);
      setACancelar(null);
      recargar();
    } catch (e) {
      setErrorCancelar(mensajeDe(e));
    } finally {
      setCancelando(false);
    }
  }

  const columnasPorRecoger: Columna<PrestamoItem>[] = [
    { clave: 'codigo', titulo: 'Código de recojo', celda: codigo, principal: true },
    { clave: 'libro', titulo: 'Libro', celda: (p) => p.titulo },
    { clave: 'solicitud', titulo: 'Solicitado el', celda: (p) => fechaHora(p.fechaSolicitud) },
    { clave: 'limite', titulo: 'Recoger hasta', celda: (p) => (p.fechaLimiteRecojo ? fechaHora(p.fechaLimiteRecojo) : '—') },
    {
      clave: 'accion',
      titulo: 'Acción',
      alinear: 'derecha',
      celda: (p) => (
        <Boton
          variante="terciario"
          tamano="sm"
          icono={<BookmarkX aria-hidden="true" />}
          onClick={() => {
            setACancelar(p);
            setErrorCancelar(null);
          }}
          aria-label={`Cancelar la solicitud ${p.codigoRecojo}`}
        >
          Cancelar
        </Boton>
      ),
    },
  ];

  const pestanas: { id: Pestana; texto: string; icono: ReactNode; filas: PrestamoItem[] }[] = [
    { id: 'por-recoger', texto: 'Por recoger', icono: <Clock aria-hidden="true" />, filas: porRecoger },
    { id: 'activos', texto: 'Activos', icono: <BookMarked aria-hidden="true" />, filas: activos },
    { id: 'historial', texto: 'Historial', icono: <History aria-hidden="true" />, filas: historial },
  ];
  const actual = pestanas.find((p) => p.id === pestana)!;

  return (
    <div className={estilos.pagina}>
      <div className={estilos.pestanas} role="tablist" aria-label="Préstamos">
        {pestanas.map((p) => (
          <button
            key={p.id}
            type="button"
            role="tab"
            id={`pestana-${p.id}`}
            aria-selected={pestana === p.id}
            aria-controls="panel-prestamos"
            className={estilos.pestana}
            onClick={() => setPestana(p.id)}
          >
            {p.icono} {p.texto}
            {datos && <span className={estilos.contador}>{p.filas.length}</span>}
          </button>
        ))}
      </div>

      <div role="tabpanel" className={estilos.pagina} id="panel-prestamos" aria-labelledby={`pestana-${pestana}`}>
        {pestana === 'por-recoger' && (
          <p className={estilos.introduccion}>
            Recoge cada libro en el mostrador antes de la hora límite mostrando su código de recojo y tu carné o DNI.
            El plazo del préstamo empieza a contar cuando lo recoges.
          </p>
        )}

        {cancelada && (
          <Alerta tipo="exito" alCerrar={() => setCancelada(null)}>
            La solicitud {cancelada} fue cancelada y el ejemplar volvió al catálogo.
          </Alerta>
        )}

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

        {datos && actual.filas.length === 0 && (
          pestana === 'historial' ? (
            <EstadoVacio icono={<History />} titulo="Aún no tienes historial" mensaje="Aquí verás los libros que ya devolviste y las solicitudes que no se recogieron." />
          ) : (
            <EstadoVacio
              icono={pestana === 'activos' ? <BookMarked /> : <Clock />}
              titulo={pestana === 'activos' ? 'No tienes préstamos activos' : 'No tienes libros por recoger'}
              mensaje="Busca un libro en el catálogo y solicítalo; luego lo recoges en la biblioteca."
              accion={<Boton a="/catalogo" icono={<Library aria-hidden="true" />}>Ir al catálogo</Boton>}
            />
          )
        )}

        {datos && actual.filas.length > 0 && (
          <Tabla
            descripcion={actual.texto}
            columnas={pestana === 'por-recoger' ? columnasPorRecoger : COLUMNAS_PRESTAMO}
            filas={actual.filas}
            claveFila={(p) => p.preCodigo}
          />
        )}
      </div>

      <Modal
        abierto={aCancelar !== null}
        titulo="Cancelar solicitud"
        icono={<BookmarkX />}
        alCerrar={() => setACancelar(null)}
        bloqueado={cancelando}
        acciones={
          <>
            <Boton variante="secundario" onClick={() => setACancelar(null)} disabled={cancelando}>Mantener solicitud</Boton>
            <Boton variante="peligro" onClick={confirmarCancelacion} cargando={cancelando}>
              {cancelando ? 'Cancelando…' : 'Sí, cancelar'}
            </Boton>
          </>
        }
      >
        {aCancelar && (
          <>
            <p>
              ¿Seguro que quieres cancelar la solicitud <strong>{aCancelar.codigoRecojo}</strong> de <strong>{aCancelar.titulo}</strong>?
            </p>
            <p className="texto-secundario">El ejemplar volverá a estar disponible para otros lectores. Esta acción no se puede deshacer.</p>
            {errorCancelar && <Alerta tipo="error" titulo="No se pudo cancelar">{errorCancelar}</Alerta>}
          </>
        )}
      </Modal>
    </div>
  );
}
