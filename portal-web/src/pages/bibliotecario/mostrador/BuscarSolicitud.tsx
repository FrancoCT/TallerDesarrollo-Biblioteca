import { useState, type FormEvent } from 'react';
import { PackageCheck, TicketCheck, UserRound } from 'lucide-react';
import { mensajeDe } from '../../../api/cliente';
import { buscarPorCodigoRecojo } from '../../../api/servicios';
import type { EstadoPrestamo, RecojoDetalle } from '../../../api/tipos';
import { Alerta, Boton, CampoTexto, Insignia, Tarjeta, type TonoInsignia } from '../../../components/ui';
import { fechaHora } from '../../../utils/formato';
import { esCodigoRecojo } from '../../../utils/validacion';
import gestion from '../Gestion.module.css';
import type { SolicitudAEntregar } from './ModalEntrega';
import estilos from './Mostrador.module.css';

// Estado de la solicitud tal como lo ve el bibliotecario
const ESTADOS: Record<EstadoPrestamo, { tono: TonoInsignia; texto: string }> = {
  SOLICITADO: { tono: 'amarillo', texto: 'Por recoger' },
  ACTIVO: { tono: 'verde', texto: 'Ya entregado' },
  DEVUELTO: { tono: 'marron', texto: 'Devuelto' },
  DEVUELTO_CON_RETRASO: { tono: 'marron', texto: 'Devuelto' },
  CANCELADO: { tono: 'marron', texto: 'Cancelado por el lector' },
  EXPIRADO: { tono: 'rojo', texto: 'No se recogió a tiempo' },
};

interface Props {
  alEntregar: (s: SolicitudAEntregar) => void;
  alAtender: (codigoUniversitario: string) => void;
}

// Flujo principal de ventanilla: el lector muestra el código de recojo (R-000123) que recibió al solicitar.
// Tras una entrega, el padre cambia su key para limpiar el detalle.
export default function BuscarSolicitud({ alEntregar, alAtender }: Props) {
  const [codigo, setCodigo] = useState('');
  const [errorCampo, setErrorCampo] = useState<string>();
  const [error, setError] = useState<string | null>(null);
  const [solicitud, setSolicitud] = useState<RecojoDetalle | null>(null);
  const [buscando, setBuscando] = useState(false);

  async function buscar(e: FormEvent) {
    e.preventDefault();
    const valor = codigo.trim().toUpperCase();
    setSolicitud(null);
    setError(null);
    if (!esCodigoRecojo(valor)) {
      setErrorCampo('El código de recojo debe tener el formato R-000123');
      return;
    }
    setErrorCampo(undefined);
    setBuscando(true);
    try {
      setSolicitud(await buscarPorCodigoRecojo(valor));
    } catch (err) {
      setError(mensajeDe(err));
    } finally {
      setBuscando(false);
    }
  }

  const entregable = solicitud && solicitud.vigente;

  return (
    <Tarjeta titulo="Entregar por código de recojo" icono={<TicketCheck />} className={estilos.busqueda}>
      <form onSubmit={buscar} noValidate className={estilos.enLinea}>
        <CampoTexto
          etiqueta="Código de recojo"
          placeholder="R-000123"
          value={codigo}
          onChange={(e) => {
            setCodigo(e.target.value.toUpperCase().slice(0, 8));
            setErrorCampo(undefined);
          }}
          error={errorCampo}
          ayuda="El código que el lector recibió al solicitar el libro."
          autoFocus
          className={estilos.crece}
        />
        <Boton type="submit" cargando={buscando} className={estilos.botonBuscar}>Buscar</Boton>
      </form>

      {error && <Alerta tipo="error" alCerrar={() => setError(null)}>{error}</Alerta>}

      {solicitud && (
        <div className={estilos.detalleSolicitud}>
          <div className={estilos.insignias}>
            <span className={estilos.codigo}>{solicitud.codigoRecojo}</span>
            <Insignia tono={ESTADOS[solicitud.estado].tono}>{ESTADOS[solicitud.estado].texto}</Insignia>
            {solicitud.estado === 'SOLICITADO' && !solicitud.vigente && <Insignia tono="rojo">Plazo vencido</Insignia>}
          </div>
          <dl className={gestion.detalle}>
            <dt>Lector</dt>
            <dd>{solicitud.nombres} {solicitud.apellidos}</dd>
            <dt>Código</dt>
            <dd className={estilos.codigo}>{solicitud.codigoUniversitario}</dd>
            <dt>DNI</dt>
            <dd className={estilos.codigo}>{solicitud.dni}</dd>
            <dt>Libro</dt>
            <dd>{solicitud.tituloLibro}</dd>
            <dt>Ubicación</dt>
            <dd><span className={gestion.ubicacion}>{solicitud.ubicacion}</span></dd>
            <dt>Recoger hasta</dt>
            <dd>{fechaHora(solicitud.fechaLimiteRecojo)}</dd>
          </dl>
          <div className={estilos.botones}>
            {entregable && (
              <Boton
                tamano="sm"
                icono={<PackageCheck aria-hidden="true" />}
                onClick={() =>
                  alEntregar({
                    preCodigo: solicitud.preCodigo,
                    codigoRecojo: solicitud.codigoRecojo,
                    titulo: solicitud.tituloLibro,
                    fechaLimiteRecojo: solicitud.fechaLimiteRecojo,
                    lector: `${solicitud.nombres} ${solicitud.apellidos}`,
                  })
                }
              >
                Entregar
              </Boton>
            )}
            <Boton tamano="sm" variante="secundario" icono={<UserRound aria-hidden="true" />} onClick={() => alAtender(solicitud.codigoUniversitario)}>
              Atender a este lector
            </Boton>
          </div>
        </div>
      )}
    </Tarjeta>
  );
}
