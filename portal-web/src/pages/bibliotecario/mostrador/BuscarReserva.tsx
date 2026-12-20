import { useState, type FormEvent } from 'react';
import { PackageCheck, TicketCheck, UserRound } from 'lucide-react';
import { mensajeDe } from '../../../api/cliente';
import { buscarReserva } from '../../../api/servicios';
import type { ReservaDetalle } from '../../../api/tipos';
import { InsigniaReserva } from '../../../components/Estados';
import { Alerta, Boton, CampoTexto, Insignia, Tarjeta } from '../../../components/ui';
import { fechaHora } from '../../../utils/formato';
import { esCodigoReserva } from '../../../utils/validacion';
import gestion from '../Gestion.module.css';
import type { ReservaAEntregar } from './ModalEntrega';
import estilos from './Mostrador.module.css';

interface Props {
  alEntregar: (r: ReservaAEntregar) => void;
  alAtender: (codigoUniversitario: string) => void;
}

// Para cuando el lector solo trae el código de su reserva (R-000123).
// Tras una entrega, el padre cambia su key para limpiar el detalle.
export default function BuscarReserva({ alEntregar, alAtender }: Props) {
  const [codigo, setCodigo] = useState('');
  const [errorCampo, setErrorCampo] = useState<string>();
  const [error, setError] = useState<string | null>(null);
  const [reserva, setReserva] = useState<ReservaDetalle | null>(null);
  const [buscando, setBuscando] = useState(false);

  async function buscar(e: FormEvent) {
    e.preventDefault();
    const valor = codigo.trim().toUpperCase();
    setReserva(null);
    setError(null);
    if (!esCodigoReserva(valor)) {
      setErrorCampo('El código de reserva debe tener el formato R-000123');
      return;
    }
    setErrorCampo(undefined);
    setBuscando(true);
    try {
      setReserva(await buscarReserva(valor));
    } catch (err) {
      setError(mensajeDe(err));
    } finally {
      setBuscando(false);
    }
  }

  const entregable = reserva && reserva.estado === 'PENDIENTE' && reserva.vigente;

  return (
    <Tarjeta titulo="Buscar reserva por código" icono={<TicketCheck />} className={estilos.busqueda}>
      <form onSubmit={buscar} noValidate className={estilos.enLinea}>
        <CampoTexto
          etiqueta="Código de reserva"
          placeholder="R-000123"
          value={codigo}
          onChange={(e) => {
            setCodigo(e.target.value.toUpperCase().slice(0, 8));
            setErrorCampo(undefined);
          }}
          error={errorCampo}
          ayuda="El código que el lector recibió al reservar."
          className={estilos.crece}
        />
        <Boton type="submit" variante="secundario" cargando={buscando} className={estilos.botonBuscar}>Buscar</Boton>
      </form>

      {error && <Alerta tipo="error" alCerrar={() => setError(null)}>{error}</Alerta>}

      {reserva && (
        <div className={estilos.detalleReserva}>
          <div className={estilos.insignias}>
            <span className={estilos.codigo}>{reserva.numero}</span>
            <InsigniaReserva estado={reserva.estado} />
            {reserva.estado === 'PENDIENTE' && !reserva.vigente && <Insignia tono="rojo">Plazo vencido</Insignia>}
          </div>
          <dl className={gestion.detalle}>
            <dt>Lector</dt>
            <dd>{reserva.nombres} {reserva.apellidos}</dd>
            <dt>Código</dt>
            <dd className={estilos.codigo}>{reserva.codigoUniversitario}</dd>
            <dt>DNI</dt>
            <dd className={estilos.codigo}>{reserva.dni}</dd>
            <dt>Libro</dt>
            <dd>{reserva.tituloLibro}</dd>
            <dt>Ubicación</dt>
            <dd><span className={gestion.ubicacion}>{reserva.ubicacion}</span></dd>
            <dt>Recoger hasta</dt>
            <dd>{fechaHora(reserva.fechaLimite)}</dd>
          </dl>
          <div className={estilos.botones}>
            {entregable && (
              <Boton
                tamano="sm"
                icono={<PackageCheck aria-hidden="true" />}
                onClick={() =>
                  alEntregar({
                    resCodigo: reserva.resCodigo,
                    numero: reserva.numero,
                    titulo: reserva.tituloLibro,
                    fechaLimite: reserva.fechaLimite,
                    lector: `${reserva.nombres} ${reserva.apellidos}`,
                  })
                }
              >
                Entregar
              </Boton>
            )}
            <Boton tamano="sm" variante="secundario" icono={<UserRound aria-hidden="true" />} onClick={() => alAtender(reserva.codigoUniversitario)}>
              Atender a este lector
            </Boton>
          </div>
        </div>
      )}
    </Tarjeta>
  );
}
