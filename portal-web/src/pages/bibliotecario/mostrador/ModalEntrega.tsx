import { useState, type FormEvent } from 'react';
import { PackageCheck } from 'lucide-react';
import { mensajeDe } from '../../../api/cliente';
import { entregarReserva } from '../../../api/servicios';
import type { Comprobante } from '../../../api/tipos';
import { Alerta, Boton, CampoTexto, Modal } from '../../../components/ui';
import { fechaHora } from '../../../utils/formato';
import { esCodigoUniversitario, esDni, soloDigitos } from '../../../utils/validacion';
import estilos from '../Gestion.module.css';

export interface ReservaAEntregar {
  resCodigo: number;
  numero: string;
  titulo: string;
  fechaLimite: string;
  lector?: string;
}

interface Props {
  reserva: ReservaAEntregar | null;
  alCerrar: () => void;
  alEntregar: (c: Comprobante, numero: string) => void;
}

// CU-12 / RN10: la entrega exige el documento que presenta el lector (DNI o código universitario).
// No se rellena solo: el backend lo compara con los datos del dueño de la reserva.
export default function ModalEntrega({ reserva, alCerrar, alEntregar }: Props) {
  const [documento, setDocumento] = useState('');
  const [errorCampo, setErrorCampo] = useState<string>();
  const [error, setError] = useState<string | null>(null);
  const [guardando, setGuardando] = useState(false);

  function cerrar() {
    setDocumento('');
    setErrorCampo(undefined);
    setError(null);
    alCerrar();
  }

  async function confirmar(e?: FormEvent) {
    e?.preventDefault();
    if (!reserva || guardando) return;
    if (!esDni(documento) && !esCodigoUniversitario(documento)) {
      setErrorCampo('Ingrese el DNI (8 dígitos) o el código universitario (10 dígitos)');
      return;
    }
    setGuardando(true);
    setError(null);
    try {
      const comprobante = await entregarReserva(reserva.resCodigo, documento);
      setDocumento('');
      alEntregar(comprobante, reserva.numero);
    } catch (err) {
      setError(mensajeDe(err));
    } finally {
      setGuardando(false);
    }
  }

  return (
    <Modal
      abierto={reserva !== null}
      titulo="Entregar reserva"
      icono={<PackageCheck />}
      alCerrar={cerrar}
      bloqueado={guardando}
      acciones={
        <>
          <Boton variante="secundario" onClick={cerrar} disabled={guardando}>Cancelar</Boton>
          <Boton onClick={() => confirmar()} cargando={guardando}>{guardando ? 'Guardando…' : 'Entregar y registrar préstamo'}</Boton>
        </>
      }
    >
      {reserva && (
        <form onSubmit={confirmar} noValidate className={estilos.formulario}>
          <dl className={estilos.detalle}>
            <dt>Reserva</dt>
            <dd className={estilos.codigo}>{reserva.numero}</dd>
            <dt>Libro</dt>
            <dd>{reserva.titulo}</dd>
            {reserva.lector && (
              <>
                <dt>Lector</dt>
                <dd>{reserva.lector}</dd>
              </>
            )}
            <dt>Recoger hasta</dt>
            <dd>{fechaHora(reserva.fechaLimite)}</dd>
          </dl>
          <CampoTexto
            etiqueta="Documento que presenta el lector"
            inputMode="numeric"
            placeholder="DNI o código universitario"
            value={documento}
            onChange={(e) => {
              setDocumento(soloDigitos(e.target.value, 10));
              setErrorCampo(undefined);
            }}
            error={errorCampo}
            ayuda="Se verifica que coincida con el dueño de la reserva (RN10)."
            autoFocus
          />
          {error && <Alerta tipo="error" titulo="No se pudo entregar">{error}</Alerta>}
        </form>
      )}
    </Modal>
  );
}
