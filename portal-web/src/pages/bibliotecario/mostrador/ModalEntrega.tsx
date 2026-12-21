import { useState, type FormEvent } from 'react';
import { PackageCheck } from 'lucide-react';
import { mensajeDe } from '../../../api/cliente';
import { entregarLibro } from '../../../api/servicios';
import type { Comprobante } from '../../../api/tipos';
import { Alerta, Boton, CampoTexto, Modal } from '../../../components/ui';
import { fechaHora } from '../../../utils/formato';
import { esCodigoUniversitario, esDni, soloDigitos } from '../../../utils/validacion';
import estilos from '../Gestion.module.css';

export interface SolicitudAEntregar {
  preCodigo: number;
  codigoRecojo: string;
  titulo: string;
  fechaLimiteRecojo: string;
  lector?: string;
}

interface Props {
  solicitud: SolicitudAEntregar | null;
  alCerrar: () => void;
  alEntregar: (c: Comprobante, codigoRecojo: string) => void;
}

// CU-12 / RN10: la entrega exige el documento que presenta el lector (DNI o código universitario).
// No se rellena solo: el backend lo compara con los datos de quien hizo la solicitud.
export default function ModalEntrega({ solicitud, alCerrar, alEntregar }: Props) {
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
    if (!solicitud || guardando) return;
    if (!esDni(documento) && !esCodigoUniversitario(documento)) {
      setErrorCampo('Ingrese el DNI (8 dígitos) o el código universitario (10 dígitos)');
      return;
    }
    setGuardando(true);
    setError(null);
    try {
      const comprobante = await entregarLibro(solicitud.preCodigo, documento);
      setDocumento('');
      alEntregar(comprobante, solicitud.codigoRecojo);
    } catch (err) {
      setError(mensajeDe(err));
    } finally {
      setGuardando(false);
    }
  }

  return (
    <Modal
      abierto={solicitud !== null}
      titulo="Entregar libro"
      icono={<PackageCheck />}
      alCerrar={cerrar}
      bloqueado={guardando}
      acciones={
        <>
          <Boton variante="secundario" onClick={cerrar} disabled={guardando}>Cancelar</Boton>
          <Boton onClick={() => confirmar()} cargando={guardando}>{guardando ? 'Guardando…' : 'Entregar libro'}</Boton>
        </>
      }
    >
      {solicitud && (
        <form onSubmit={confirmar} noValidate className={estilos.formulario}>
          <dl className={estilos.detalle}>
            <dt>Código de recojo</dt>
            <dd className={estilos.codigo}>{solicitud.codigoRecojo}</dd>
            <dt>Libro</dt>
            <dd>{solicitud.titulo}</dd>
            {solicitud.lector && (
              <>
                <dt>Lector</dt>
                <dd>{solicitud.lector}</dd>
              </>
            )}
            <dt>Recoger hasta</dt>
            <dd>{fechaHora(solicitud.fechaLimiteRecojo)}</dd>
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
            ayuda="Se verifica que coincida con quien hizo la solicitud (RN10). El plazo del préstamo empieza hoy."
            autoFocus
          />
          {error && <Alerta tipo="error" titulo="No se pudo entregar">{error}</Alerta>}
        </form>
      )}
    </Modal>
  );
}
