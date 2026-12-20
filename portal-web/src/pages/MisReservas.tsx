import { useState } from 'react';
import { Bookmark, BookmarkX, Library, RotateCcw } from 'lucide-react';
import { mensajeDe } from '../api/cliente';
import { cancelarReserva, obtenerMisReservas } from '../api/servicios';
import type { ReservaItem } from '../api/tipos';
import { InsigniaReserva } from '../components/Estados';
import { Alerta, Boton, Cargando, EstadoVacio, Modal, Tabla, type Columna } from '../components/ui';
import { fechaHora } from '../utils/formato';
import { useCarga } from '../utils/useCarga';
import estilos from './Pestanas.module.css';

export default function MisReservas() {
  const { datos, error, cargando, recargar } = useCarga(obtenerMisReservas, []);
  const [aCancelar, setACancelar] = useState<ReservaItem | null>(null);
  const [cancelando, setCancelando] = useState(false);
  const [errorCancelar, setErrorCancelar] = useState<string | null>(null);
  const [cancelada, setCancelada] = useState<string | null>(null);

  function pedirConfirmacion(r: ReservaItem) {
    setACancelar(r);
    setErrorCancelar(null);
  }

  async function confirmarCancelacion() {
    if (!aCancelar) return;
    setCancelando(true);
    setErrorCancelar(null);
    try {
      await cancelarReserva(aCancelar.resCodigo);
      setCancelada(aCancelar.numero);
      setACancelar(null);
      recargar(); // la lista se actualiza con el nuevo estado
    } catch (e) {
      setErrorCancelar(mensajeDe(e));
    } finally {
      setCancelando(false);
    }
  }

  const columnas: Columna<ReservaItem>[] = [
    { clave: 'codigo', titulo: 'Código', celda: (r) => <span className={estilos.codigo}>{r.numero}</span>, principal: true },
    { clave: 'libro', titulo: 'Libro', celda: (r) => r.titulo },
    { clave: 'reserva', titulo: 'Reservada el', celda: (r) => fechaHora(r.fechaReserva) },
    { clave: 'limite', titulo: 'Recoger hasta', celda: (r) => fechaHora(r.fechaLimite) },
    { clave: 'estado', titulo: 'Estado', celda: (r) => <InsigniaReserva estado={r.estado} /> },
    {
      clave: 'accion',
      titulo: 'Acción',
      alinear: 'derecha',
      celda: (r) =>
        r.estado === 'PENDIENTE' ? (
          <Boton
            variante="terciario"
            tamano="sm"
            icono={<BookmarkX aria-hidden="true" />}
            onClick={() => pedirConfirmacion(r)}
            aria-label={`Cancelar la reserva ${r.numero}`}
          >
            Cancelar reserva
          </Boton>
        ) : (
          '—'
        ),
    },
  ];

  return (
    <div className={estilos.pagina}>
      <p className={estilos.introduccion}>
        Recoge tus libros reservados en el mostrador antes de la fecha límite presentando el código de reserva.
      </p>

      {cancelada && (
        <Alerta tipo="exito" alCerrar={() => setCancelada(null)}>
          La reserva {cancelada} fue cancelada y el ejemplar volvió al catálogo.
        </Alerta>
      )}

      {cargando && !datos && <Cargando tipo="filas" cantidad={3} etiqueta="Cargando tus reservas…" />}

      {error && (
        <Alerta
          tipo="error"
          titulo="No pudimos cargar tus reservas"
          accion={<Boton variante="secundario" tamano="sm" icono={<RotateCcw aria-hidden="true" />} onClick={recargar}>Reintentar</Boton>}
        >
          {error}
        </Alerta>
      )}

      {datos && datos.length === 0 && (
        <EstadoVacio
          icono={<Bookmark />}
          titulo="No tienes reservas"
          mensaje="Cuando reserves un libro desde el catálogo, aparecerá aquí con su código y fecha límite."
          accion={<Boton a="/catalogo" icono={<Library aria-hidden="true" />}>Ir al catálogo</Boton>}
        />
      )}

      {datos && datos.length > 0 && (
        <Tabla descripcion="Mis reservas" columnas={columnas} filas={datos} claveFila={(r) => r.resCodigo} />
      )}

      <Modal
        abierto={aCancelar !== null}
        titulo="Cancelar reserva"
        icono={<BookmarkX />}
        alCerrar={() => setACancelar(null)}
        bloqueado={cancelando}
        acciones={
          <>
            <Boton variante="secundario" onClick={() => setACancelar(null)} disabled={cancelando}>Mantener reserva</Boton>
            <Boton variante="peligro" onClick={confirmarCancelacion} cargando={cancelando}>
              {cancelando ? 'Cancelando…' : 'Sí, cancelar'}
            </Boton>
          </>
        }
      >
        {aCancelar && (
          <>
            <p>
              ¿Seguro que quieres cancelar la reserva <strong>{aCancelar.numero}</strong> de <strong>{aCancelar.titulo}</strong>?
            </p>
            <p className="texto-secundario">El ejemplar volverá a estar disponible para otros lectores. Esta acción no se puede deshacer.</p>
            {errorCancelar && <Alerta tipo="error" titulo="No se pudo cancelar">{errorCancelar}</Alerta>}
          </>
        )}
      </Modal>
    </div>
  );
}
