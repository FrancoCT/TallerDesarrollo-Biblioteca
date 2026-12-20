import { useState, type ReactNode } from 'react';
import { Check, Copy, KeyRound } from 'lucide-react';
import { Alerta, Boton, Modal } from '../../components/ui';
import estilos from './Gestion.module.css';

/** Contraseña que se muestra una sola vez (inicial al registrar o temporal al restablecer) */
export interface ClaveUnaVez {
  titulo: string;
  nombre: string;
  correo: string;
  password: string;
  /** Texto bajo la contraseña */
  nota: string;
  extra?: ReactNode;
}

interface Props {
  clave: ClaveUnaVez | null;
  /** Al cerrar, el padre descarta la contraseña (pone la clave en null) */
  alCerrar: () => void;
}

// La contraseña vive solo en el estado del padre mientras el modal está abierto:
// no se guarda en sessionStorage, ni en la URL, ni va a la consola.
export default function ModalClave({ clave, alCerrar }: Props) {
  const [copiada, setCopiada] = useState(false);

  function cerrar() {
    setCopiada(false);
    alCerrar();
  }

  async function copiar() {
    if (!clave) return;
    try {
      await navigator.clipboard.writeText(clave.password);
      setCopiada(true);
    } catch {
      setCopiada(false);
    }
  }

  return (
    <Modal abierto={clave !== null} titulo={clave?.titulo ?? ''} icono={<KeyRound />} alCerrar={cerrar} acciones={<Boton onClick={cerrar}>Ya la entregué</Boton>}>
      {clave && (
        <>
          <p>Contraseña de <strong>{clave.nombre}</strong> ({clave.correo}):</p>
          <div className={estilos.clave}>
            <span className={estilos.claveTexto} aria-label={`Contraseña: ${clave.password.split('').join(' ')}`}>{clave.password}</span>
            <Boton tamano="sm" variante="secundario" icono={copiada ? <Check aria-hidden="true" /> : <Copy aria-hidden="true" />} onClick={copiar}>
              {copiada ? 'Copiada' : 'Copiar'}
            </Boton>
          </div>
          <Alerta tipo="aviso">{clave.nota}</Alerta>
          {clave.extra}
        </>
      )}
    </Modal>
  );
}
