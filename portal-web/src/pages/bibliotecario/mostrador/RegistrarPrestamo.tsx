import { useState, type FormEvent } from 'react';
import { BookPlus, Search } from 'lucide-react';
import { mensajeDe } from '../../../api/cliente';
import { buscarLibros, registrarPrestamo } from '../../../api/servicios';
import type { Comprobante, LibroCatalogo, Usuario } from '../../../api/tipos';
import { Alerta, Boton, CampoTexto, Insignia, Tarjeta } from '../../../components/ui';
import { esIsbn13Valido, soloDigitos } from '../../../utils/validacion';
import estilos from './Mostrador.module.css';

interface Props {
  lector: Usuario;
  /** Falso mientras se carga la situación del lector */
  listo: boolean;
  /** Razón por la que no puede recibir préstamos (sanción, vencido, límite…); null si puede */
  bloqueo: string | null;
  alRegistrar: (c: Comprobante) => void;
}

const MINIMO_BUSQUEDA = 3;

export default function RegistrarPrestamo({ lector, listo, bloqueo, alRegistrar }: Props) {
  const [isbn, setIsbn] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [guardando, setGuardando] = useState(false);

  // Ayuda: buscar en el catálogo para rellenar el ISBN
  const [texto, setTexto] = useState('');
  const [errorBusqueda, setErrorBusqueda] = useState<string>();
  const [resultados, setResultados] = useState<LibroCatalogo[] | null>(null);
  const [buscando, setBuscando] = useState(false);

  const deshabilitado = !listo || bloqueo !== null;
  const isbnValido = esIsbn13Valido(isbn);
  // Con los 13 dígitos ya escritos se avisa si el verificador no coincide
  const errorCampo = isbn.length === 13 && !isbnValido ? 'ISBN inválido: el dígito verificador no coincide' : undefined;

  async function confirmar(e: FormEvent) {
    e.preventDefault();
    if (guardando || deshabilitado || !isbnValido) return; // evita el doble clic: un préstamo no se registra dos veces
    setError(null);
    setGuardando(true);
    try {
      const comprobante = await registrarPrestamo(lector.codigoUniversitario, isbn);
      setIsbn('');
      setResultados(null);
      setTexto('');
      alRegistrar(comprobante);
    } catch (err) {
      setError(mensajeDe(err));
    } finally {
      setGuardando(false);
    }
  }

  async function buscar(e: FormEvent) {
    e.preventDefault();
    const q = texto.trim();
    if (q.length < MINIMO_BUSQUEDA) {
      setErrorBusqueda(`Escribe al menos ${MINIMO_BUSQUEDA} caracteres.`);
      return;
    }
    setErrorBusqueda(undefined);
    setBuscando(true);
    try {
      setResultados((await buscarLibros(q, null, 0)).contenido);
    } catch (err) {
      setErrorBusqueda(mensajeDe(err));
    } finally {
      setBuscando(false);
    }
  }

  function elegir(libro: LibroCatalogo) {
    setIsbn(libro.isbn);
    setError(null);
  }

  return (
    <Tarjeta titulo="Registrar préstamo" icono={<BookPlus />} className={estilos.accion}>
      {bloqueo && (
        <Alerta tipo="aviso" titulo="No puede recibir préstamos">
          {bloqueo}
        </Alerta>
      )}
      <form onSubmit={confirmar} noValidate className={estilos.formulario}>
        <CampoTexto
          etiqueta="ISBN del libro"
          inputMode="numeric"
          placeholder="13 dígitos"
          value={isbn}
          onChange={(e) => {
            setIsbn(soloDigitos(e.target.value, 13));
            setError(null);
          }}
          error={errorCampo}
          ayuda={errorCampo ? undefined : 'Escanéalo o elige el libro con el buscador de abajo.'}
          disabled={deshabilitado}
        />
        {error && <Alerta tipo="error" titulo="No se pudo registrar el préstamo" alCerrar={() => setError(null)}>{error}</Alerta>}
        <Boton type="submit" bloque cargando={guardando} disabled={deshabilitado || !isbnValido}>
          {guardando ? 'Guardando…' : 'Registrar préstamo'}
        </Boton>
      </form>

      <form onSubmit={buscar} noValidate className={estilos.buscadorLibro} role="search">
        <CampoTexto
          etiqueta="Buscar en el catálogo"
          type="search"
          placeholder="Título, autor o ISBN"
          icono={<Search />}
          value={texto}
          onChange={(e) => {
            setTexto(e.target.value);
            setErrorBusqueda(undefined);
          }}
          error={errorBusqueda}
          disabled={deshabilitado}
          className={estilos.crece}
        />
        <Boton type="submit" variante="secundario" cargando={buscando} disabled={deshabilitado} className={estilos.botonBuscar}>Buscar</Boton>
      </form>

      {!deshabilitado && resultados && resultados.length === 0 && <p className="texto-secundario">No hay libros para «{texto.trim()}».</p>}
      {!deshabilitado && resultados && resultados.length > 0 && (
        <ul className={estilos.resultados}>
          {resultados.slice(0, 5).map((l) => (
            <li key={l.libCodigo} className={l.isbn === isbn ? estilos.elegido : undefined}>
              <div className={estilos.resultadoTexto}>
                <span className={estilos.resultadoTitulo}>{l.titulo}</span>
                <span className="texto-secundario">{l.autor} · <span className={estilos.codigo}>{l.isbn}</span></span>
              </div>
              {l.stockDisponible > 0 ? <Insignia tono="verde">{l.disponibles}</Insignia> : <Insignia tono="rojo">Agotado</Insignia>}
              <Boton tamano="sm" variante="terciario" onClick={() => elegir(l)} disabled={l.stockDisponible === 0}>
                {l.isbn === isbn ? 'Elegido' : 'Elegir'}
              </Boton>
            </li>
          ))}
        </ul>
      )}
    </Tarjeta>
  );
}
