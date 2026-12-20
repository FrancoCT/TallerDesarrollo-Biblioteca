import { useCallback, useEffect, useRef, useState, type FormEvent } from 'react';
import { useSearchParams } from 'react-router-dom';
import { IdCard, Search, Undo2, UserRoundPlus } from 'lucide-react';
import { mensajeDe } from '../../../api/cliente';
import { obtenerMisPrestamos, obtenerUsuarioPorCodigo, registrarDevolucion } from '../../../api/servicios';
import type { Comprobante, MisPrestamos, PrestamoItem, Usuario } from '../../../api/tipos';
import { Alerta, Boton, CampoTexto, Cargando, EstadoVacio, Modal, Tarjeta } from '../../../components/ui';
import { diasHasta, fecha, plural } from '../../../utils/formato';
import { useAviso } from '../../../utils/useAviso';
import { esCodigoUniversitario, soloDigitos } from '../../../utils/validacion';
import BuscarReserva from './BuscarReserva';
import { calcularCupo } from './cupo';
import FichaLector from './FichaLector';
import ModalEntrega, { type ReservaAEntregar } from './ModalEntrega';
import RegistrarPrestamo from './RegistrarPrestamo';
import estilos from './Mostrador.module.css';

// Flujo de ventanilla: buscar lector → ficha → préstamo, devolución o entrega de reserva
export default function Mostrador() {
  const [params, setParams] = useSearchParams();
  const codigoUrl = params.get('codigo') ?? '';
  const campoCodigo = useRef<HTMLInputElement>(null);

  const [texto, setTexto] = useState(codigoUrl);
  const [errorCodigo, setErrorCodigo] = useState<string>();
  const [lector, setLector] = useState<Usuario | null>(null);
  const [situacion, setSituacion] = useState<MisPrestamos | null>(null);
  const [errorSituacion, setErrorSituacion] = useState<string | null>(null);
  const [errorLector, setErrorLector] = useState<string | null>(null);
  const [cargando, setCargando] = useState(false);
  const consulta = useRef(0); // ignora respuestas de búsquedas anteriores

  const [aDevolver, setADevolver] = useState<PrestamoItem | null>(null);
  const [devolviendo, setDevolviendo] = useState(false);
  const [errorDevolucion, setErrorDevolucion] = useState<string | null>(null);
  const [aEntregar, setAEntregar] = useState<ReservaAEntregar | null>(null);
  const [versionReserva, setVersionReserva] = useState(0);
  const { aviso, clave: claveAviso, mostrar, cerrar: cerrarAviso } = useAviso();
  const zonaAviso = useRef<HTMLDivElement>(null);

  // El resultado de cada acción queda a la vista: se desplaza hasta el aviso, junto a la ficha
  useEffect(() => {
    if (claveAviso === null) return;
    const suave = !window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    zonaAviso.current?.scrollIntoView({ behavior: suave ? 'smooth' : 'auto', block: 'center' });
  }, [claveAviso]);

  const cargarSituacion = useCallback(async (u: Usuario, n: number) => {
    setErrorSituacion(null);
    try {
      const s = await obtenerMisPrestamos(u.usuCodigo);
      if (consulta.current === n) setSituacion(s);
    } catch (e) {
      if (consulta.current === n) setErrorSituacion(mensajeDe(e));
    }
  }, []);

  const cargar = useCallback(
    async (codigo: string) => {
      const n = ++consulta.current;
      setCargando(true);
      setErrorLector(null);
      setLector(null);
      setSituacion(null);
      try {
        const u = await obtenerUsuarioPorCodigo(codigo);
        if (consulta.current !== n) return;
        setLector(u);
        await cargarSituacion(u, n);
      } catch (e) {
        if (consulta.current === n) setErrorLector(mensajeDe(e));
      } finally {
        if (consulta.current === n) setCargando(false);
      }
    },
    [cargarSituacion],
  );

  // El código de la URL (/mostrador?codigo=...) carga al lector: así funcionan "Atender" y "Ver situación"
  useEffect(() => {
    setTexto(codigoUrl);
    if (esCodigoUniversitario(codigoUrl)) {
      void cargar(codigoUrl);
    } else {
      consulta.current++;
      setLector(null);
      setSituacion(null);
      setErrorLector(null);
      setCargando(false);
    }
  }, [codigoUrl, cargar]);

  function buscar(e: FormEvent) {
    e.preventDefault();
    if (!esCodigoUniversitario(texto)) {
      setErrorCodigo('El código universitario debe tener exactamente 10 dígitos');
      return;
    }
    setErrorCodigo(undefined);
    cerrarAviso();
    if (texto === codigoUrl) void cargar(texto);
    else setParams({ codigo: texto });
  }

  function atenderOtro() {
    cerrarAviso();
    setTexto('');
    setErrorCodigo(undefined);
    setParams({});
    campoCodigo.current?.focus();
  }

  const refrescar = () => {
    if (lector) void cargarSituacion(lector, consulta.current);
  };

  function prestamoRegistrado(c: Comprobante) {
    mostrar('exito', `Préstamo N.º ${c.preCodigo} registrado`, <>«{c.tituloLibro}» para {c.lector}. Vence el {fecha(c.fechaVencimiento)}.</>);
    refrescar();
  }

  async function confirmarDevolucion() {
    if (!aDevolver || devolviendo) return;
    setDevolviendo(true);
    setErrorDevolucion(null);
    try {
      const c = await registrarDevolucion(aDevolver.preCodigo);
      setADevolver(null);
      if (c.diasRetraso > 0) {
        mostrar(
          'aviso',
          `Devolución con ${plural(c.diasRetraso, 'día', 'días')} de retraso`,
          <>
            «{c.tituloLibro}» quedó devuelto.
            {c.habilitadoDesde && <> Se generó una sanción: podrá pedir préstamos desde el {fecha(c.habilitadoDesde)}.</>}
          </>,
        );
      } else {
        mostrar('exito', 'Devolución registrada a tiempo', <>«{c.tituloLibro}» quedó devuelto sin retraso.</>);
      }
      refrescar();
    } catch (e) {
      setErrorDevolucion(mensajeDe(e));
    } finally {
      setDevolviendo(false);
    }
  }

  function reservaEntregada(c: Comprobante, numero: string) {
    setAEntregar(null);
    setVersionReserva((v) => v + 1);
    mostrar('exito', `Reserva ${numero} entregada`, <>Se registró el préstamo N.º {c.preCodigo} de «{c.tituloLibro}». Vence el {fecha(c.fechaVencimiento)}.</>);
    refrescar();
  }

  return (
    <div className={estilos.pagina}>
      {/* Dos búsquedas con la misma estructura: tarjeta con título e icono, campo y botón en línea */}
      <div className={estilos.busquedas}>
        <Tarjeta titulo="Buscar lector" icono={<IdCard />} className={estilos.busqueda}>
          <form onSubmit={buscar} noValidate className={estilos.enLinea} role="search">
            <CampoTexto
              ref={campoCodigo}
              etiqueta="Código universitario"
              inputMode="numeric"
              placeholder="10 dígitos"
              value={texto}
              onChange={(e) => {
                setTexto(soloDigitos(e.target.value, 10));
                setErrorCodigo(undefined);
              }}
              error={errorCodigo}
              ayuda="Escribe o escanea el carné y presiona Enter."
              className={estilos.crece}
              autoFocus
            />
            <Boton type="submit" icono={<Search aria-hidden="true" />} className={estilos.botonBuscar} cargando={cargando}>Buscar</Boton>
          </form>
        </Tarjeta>
        <BuscarReserva
          key={versionReserva}
          alEntregar={setAEntregar}
          alAtender={(c) => {
            cerrarAviso();
            setParams({ codigo: c });
          }}
        />
      </div>

      <div ref={zonaAviso} className={estilos.zonaAviso}>{aviso}</div>

      {cargando && <Cargando tipo="resumen" cantidad={2} etiqueta="Buscando al lector…" />}
      {errorLector && <Alerta tipo="error" titulo="No se encontró al lector" alCerrar={() => setErrorLector(null)}>{errorLector}</Alerta>}

      {!lector && !cargando && !errorLector && (
        <EstadoVacio
          icono={<IdCard />}
          titulo="Atiende a un lector"
          mensaje="Busca al lector por su código universitario para ver su situación, prestarle un libro, recibir una devolución o entregarle una reserva."
        />
      )}

      {lector && (
        <>
          <div className={estilos.atencion}>
            <FichaLector
              lector={lector}
              situacion={situacion}
              errorSituacion={errorSituacion}
              alDevolver={(p) => {
                setErrorDevolucion(null);
                setADevolver(p);
              }}
              alEntregar={(r) => setAEntregar({ resCodigo: r.resCodigo, numero: r.numero, titulo: r.titulo, fechaLimite: r.fechaLimite, lector: `${lector.nombres} ${lector.apellidos}` })}
            />
            <RegistrarPrestamo
              lector={lector}
              listo={situacion !== null}
              bloqueo={situacion ? calcularCupo(lector, situacion).bloqueo : null}
              alRegistrar={prestamoRegistrado}
            />
          </div>
          <div className={estilos.otro}>
            <Boton variante="secundario" icono={<UserRoundPlus aria-hidden="true" />} onClick={atenderOtro}>Atender a otro lector</Boton>
          </div>
        </>
      )}

      <Modal
        abierto={aDevolver !== null}
        titulo="Registrar devolución"
        icono={<Undo2 />}
        alCerrar={() => setADevolver(null)}
        bloqueado={devolviendo}
        acciones={
          <>
            <Boton variante="secundario" onClick={() => setADevolver(null)} disabled={devolviendo}>Cancelar</Boton>
            <Boton onClick={confirmarDevolucion} cargando={devolviendo}>{devolviendo ? 'Guardando…' : 'Confirmar devolución'}</Boton>
          </>
        }
      >
        {aDevolver && (
          <>
            <p>
              ¿Confirmas la devolución de <strong>{aDevolver.titulo}</strong>
              {lector && <> de {lector.nombres} {lector.apellidos}</>}?
            </p>
            {diasHasta(aDevolver.fechaVencimiento) >= 0 ? (
              <Alerta tipo="exito">Vence el {fecha(aDevolver.fechaVencimiento)}. Se devuelve a tiempo.</Alerta>
            ) : (
              <Alerta tipo="aviso">
                Venció hace {plural(-diasHasta(aDevolver.fechaVencimiento), 'día', 'días')}. Se generará una sanción automáticamente.
              </Alerta>
            )}
            {errorDevolucion && <Alerta tipo="error" titulo="No se pudo registrar la devolución">{errorDevolucion}</Alerta>}
          </>
        )}
      </Modal>

      <ModalEntrega reserva={aEntregar} alCerrar={() => setAEntregar(null)} alEntregar={reservaEntregada} />
    </div>
  );
}
