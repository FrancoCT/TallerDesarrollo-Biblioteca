import { useEffect, useState, type FormEvent } from 'react';
import { useSearchParams } from 'react-router-dom';
import { BookPlus, Pencil, Power, PowerOff, RotateCcw, Search, SearchX } from 'lucide-react';
import { mensajeDe } from '../../api/cliente';
import { buscarLibros, cambiarEstadoLibro, listarCategorias, obtenerLibroPorIsbn } from '../../api/servicios';
import type { LibroCatalogo, LibroContrato } from '../../api/tipos';
import Portada from '../../components/Portada';
import {
  Alerta, Boton, CampoTexto, Cargando, EstadoVacio, Insignia, Modal, Paginacion, Selector, Tabla, Tarjeta, type Columna,
} from '../../components/ui';
import { plural } from '../../utils/formato';
import { useAviso } from '../../utils/useAviso';
import { useCarga } from '../../utils/useCarga';
import { errorIsbn, soloDigitos } from '../../utils/validacion';
import FormularioLibro from './FormularioLibro';
import estilos from './Gestion.module.css';

const MINIMO_BUSQUEDA = 3;

/** Libro sobre el que se cambia el estado (desde la tabla o desde "Reactivar por ISBN") */
interface CambioEstado {
  libCodigo: number;
  titulo: string;
  isbn: string;
  activar: boolean;
}

export default function GestionLibros() {
  const [params, setParams] = useSearchParams();
  const [texto, setTexto] = useState('');
  const [q, setQ] = useState('');
  const [categoria, setCategoria] = useState<number | null>(null);
  const [pagina, setPagina] = useState(0);
  const [errorBusqueda, setErrorBusqueda] = useState<string>();

  const categorias = useCarga(() => listarCategorias(false), []);
  const libros = useCarga(() => buscarLibros(q, categoria, pagina), [q, categoria, pagina]);
  const { aviso, mostrar } = useAviso();

  // Formulario (registrar / editar)
  const [formulario, setFormulario] = useState<{ abierto: boolean; libro: LibroCatalogo | null; version: number }>({
    abierto: false, libro: null, version: 0,
  });

  // Dar de baja / reactivar
  const [cambio, setCambio] = useState<CambioEstado | null>(null);
  const [cambiando, setCambiando] = useState(false);
  const [errorCambio, setErrorCambio] = useState<string | null>(null);

  // Reactivar por ISBN (GET /api/libros solo lista libros activos)
  const [isbnBaja, setIsbnBaja] = useState('');
  const [errorIsbnBaja, setErrorIsbnBaja] = useState<string>();
  const [encontrado, setEncontrado] = useState<LibroContrato | null>(null);
  const [buscandoIsbn, setBuscandoIsbn] = useState(false);

  // Accesos rápidos del panel: /gestion/libros?nuevo=1
  useEffect(() => {
    if (params.get('nuevo') === '1') {
      abrir(null);
      setParams({}, { replace: true });
    }
  }, [params, setParams]);

  function abrir(libro: LibroCatalogo | null) {
    setFormulario((f) => ({ abierto: true, libro, version: f.version + 1 }));
  }

  function buscar(e: FormEvent) {
    e.preventDefault();
    const limpio = texto.trim();
    if (limpio.length > 0 && limpio.length < MINIMO_BUSQUEDA) {
      setErrorBusqueda(`Escribe al menos ${MINIMO_BUSQUEDA} caracteres para buscar.`);
      return;
    }
    setErrorBusqueda(undefined);
    setPagina(0);
    setQ(limpio);
  }

  function guardado(libro: LibroCatalogo, nuevo: boolean) {
    setFormulario((f) => ({ ...f, abierto: false }));
    mostrar('exito', nuevo ? 'Libro registrado' : 'Cambios guardados', <>«{libro.titulo}» ({libro.disponibles} disponibles).</>);
    libros.recargar();
  }

  async function confirmarCambio() {
    if (!cambio || cambiando) return;
    setCambiando(true);
    setErrorCambio(null);
    try {
      await cambiarEstadoLibro(cambio.libCodigo, cambio.activar);
      mostrar(
        'exito',
        cambio.activar ? 'Libro reactivado' : 'Libro dado de baja',
        cambio.activar ? (
          <>«{cambio.titulo}» vuelve a aparecer en el catálogo.</>
        ) : (
          <>«{cambio.titulo}» ya no aparece en la lista. Para reactivarlo, usa "Reactivar por ISBN" con <strong>{cambio.isbn}</strong>.</>
        ),
      );
      setCambio(null);
      setEncontrado(null);
      setIsbnBaja('');
      libros.recargar();
    } catch (e) {
      setErrorCambio(mensajeDe(e)); // 409 RN08: "tiene N ejemplar(es) prestado(s) o reservado(s)"
    } finally {
      setCambiando(false);
    }
  }

  async function buscarPorIsbn(e: FormEvent) {
    e.preventDefault();
    setEncontrado(null);
    const problema = errorIsbn(isbnBaja);
    setErrorIsbnBaja(problema);
    if (problema) return;
    setBuscandoIsbn(true);
    try {
      setEncontrado(await obtenerLibroPorIsbn(isbnBaja));
    } catch (err) {
      setErrorIsbnBaja(mensajeDe(err));
    } finally {
      setBuscandoIsbn(false);
    }
  }

  const columnas: Columna<LibroCatalogo>[] = [
    {
      clave: 'libro',
      titulo: 'Libro',
      principal: true,
      celda: (l) => (
        <span className={estilos.libro}>
          <Portada titulo={l.titulo} codigo={l.libCodigo} mini />
          <span className={estilos.libroTexto}>
            {l.titulo}
            <span className={estilos.secundario}>{l.autor}</span>
          </span>
        </span>
      ),
    },
    { clave: 'isbn', titulo: 'ISBN', celda: (l) => <span className={estilos.codigo}>{l.isbn}</span> },
    { clave: 'categoria', titulo: 'Categoría', celda: (l) => l.categoria },
    {
      clave: 'disponibles',
      titulo: 'Disponibles',
      celda: (l) => (l.stockDisponible > 0 ? <Insignia tono="verde">{l.disponibles}</Insignia> : <Insignia tono="rojo">Agotado ({l.disponibles})</Insignia>),
    },
    { clave: 'ubicacion', titulo: 'Ubicación', celda: (l) => (l.ubicacion ? <span className={estilos.ubicacion}>{l.ubicacion}</span> : '—') },
    { clave: 'estado', titulo: 'Estado', celda: (l) => (l.estado ? <Insignia tono="verde">Activo</Insignia> : <Insignia tono="marron">De baja</Insignia>) },
    {
      clave: 'acciones',
      titulo: 'Acciones',
      alinear: 'derecha',
      celda: (l) => (
        <span className={estilos.acciones}>
          <Boton tamano="sm" variante="terciario" icono={<Pencil aria-hidden="true" />} onClick={() => abrir(l)} aria-label={`Editar ${l.titulo}`}>
            Editar
          </Boton>
          <Boton
            tamano="sm"
            variante="terciario"
            icono={<PowerOff aria-hidden="true" />}
            onClick={() => {
              setErrorCambio(null);
              setCambio({ libCodigo: l.libCodigo, titulo: l.titulo, isbn: l.isbn, activar: false });
            }}
            aria-label={`Dar de baja ${l.titulo}`}
          >
            Dar de baja
          </Boton>
        </span>
      ),
    },
  ];

  const resultado = libros.datos;

  return (
    <div className={estilos.pagina}>
      <form onSubmit={buscar} noValidate className={estilos.herramientas} role="search">
        <CampoTexto
          etiqueta="Buscar libro"
          type="search"
          placeholder="Título, autor o ISBN"
          icono={<Search />}
          value={texto}
          onChange={(e) => {
            setTexto(e.target.value);
            setErrorBusqueda(undefined);
          }}
          error={errorBusqueda}
          className={estilos.busqueda}
        />
        <Selector
          etiqueta="Categoría"
          vacio="Todas"
          opciones={(categorias.datos ?? []).filter((c) => c.estado).map((c) => ({ valor: String(c.catCodigo), texto: c.nombre }))}
          value={categoria === null ? '' : String(categoria)}
          onChange={(e) => {
            setCategoria(e.target.value ? Number(e.target.value) : null);
            setPagina(0);
          }}
          className={estilos.filtro}
        />
        <Boton type="submit" variante="secundario">Buscar</Boton>
        <Boton className={estilos.accionPrincipal} icono={<BookPlus aria-hidden="true" />} onClick={() => abrir(null)}>Registrar libro</Boton>
      </form>

      {aviso}

      {libros.error && (
        <Alerta tipo="error" titulo="No pudimos cargar los libros" accion={<Boton tamano="sm" variante="secundario" icono={<RotateCcw aria-hidden="true" />} onClick={libros.recargar}>Reintentar</Boton>}>
          {libros.error}
        </Alerta>
      )}
      {libros.cargando && !resultado && <Cargando tipo="filas" cantidad={5} etiqueta="Cargando libros…" />}

      {resultado && (
        <>
          <p className={estilos.nota}>
            {plural(resultado.totalElementos, 'libro activo', 'libros activos')}
            {q && <> para «{q}»</>}
          </p>
          {resultado.contenido.length === 0 ? (
            <EstadoVacio icono={<SearchX />} titulo="No hay libros" mensaje="Prueba con otra búsqueda u otra categoría." />
          ) : (
            <Tabla descripcion="Libros del catálogo" columnas={columnas} filas={resultado.contenido} claveFila={(l) => l.libCodigo} />
          )}
          <Paginacion pagina={resultado.pagina} totalPaginas={resultado.totalPaginas} alCambiar={setPagina} />
        </>
      )}

      <Tarjeta titulo="Reactivar por ISBN" icono={<Power />}>
        <p className={estilos.nota}>
          Los libros dados de baja no aparecen en la lista. Si conoces su ISBN, búscalo aquí para reactivarlo.
        </p>
        <form onSubmit={buscarPorIsbn} noValidate className={estilos.enLinea}>
          <CampoTexto
            etiqueta="ISBN del libro dado de baja"
            inputMode="numeric"
            placeholder="13 dígitos"
            value={isbnBaja}
            onChange={(e) => {
              setIsbnBaja(soloDigitos(e.target.value, 13));
              setErrorIsbnBaja(undefined);
            }}
            error={errorIsbnBaja}
            className={estilos.busqueda}
          />
          <Boton type="submit" variante="secundario" cargando={buscandoIsbn}>Buscar</Boton>
        </form>
        {encontrado && encontrado.estado && (
          <Alerta tipo="info" alCerrar={() => setEncontrado(null)}>«{encontrado.titulo}» está activo y aparece en la lista.</Alerta>
        )}
        {encontrado && !encontrado.estado && (
          <Alerta
            tipo="aviso"
            titulo={`«${encontrado.titulo}» está dado de baja`}
            accion={
              <Boton
                tamano="sm"
                icono={<Power aria-hidden="true" />}
                onClick={() => {
                  setErrorCambio(null);
                  setCambio({ libCodigo: encontrado.libCodigo, titulo: encontrado.titulo, isbn: encontrado.isbn, activar: true });
                }}
              >
                Reactivar
              </Boton>
            }
          >
            {encontrado.autor} · {encontrado.stockTotal} ejemplares
          </Alerta>
        )}
      </Tarjeta>

      {categorias.datos && (
        <FormularioLibro
          key={formulario.version}
          abierto={formulario.abierto}
          libro={formulario.libro}
          categorias={categorias.datos}
          alCerrar={() => setFormulario((f) => ({ ...f, abierto: false }))}
          alGuardar={guardado}
        />
      )}

      <Modal
        abierto={cambio !== null}
        titulo={cambio?.activar ? 'Reactivar libro' : 'Dar de baja libro'}
        icono={cambio?.activar ? <Power /> : <PowerOff />}
        alCerrar={() => setCambio(null)}
        bloqueado={cambiando}
        acciones={
          <>
            <Boton variante="secundario" onClick={() => setCambio(null)} disabled={cambiando}>Cancelar</Boton>
            <Boton variante={cambio?.activar ? 'principal' : 'peligro'} onClick={confirmarCambio} cargando={cambiando}>
              {cambiando ? 'Guardando…' : cambio?.activar ? 'Reactivar' : 'Dar de baja'}
            </Boton>
          </>
        }
      >
        {cambio && (
          <>
            <p>
              {cambio.activar ? '¿Reactivar' : '¿Dar de baja'} <strong>{cambio.titulo}</strong> (ISBN <span className={estilos.codigo}>{cambio.isbn}</span>)?
            </p>
            <p className="texto-secundario">
              {cambio.activar
                ? 'Volverá a aparecer en el catálogo y se podrá prestar.'
                : 'Dejará de aparecer en el catálogo. No se puede dar de baja si tiene ejemplares prestados o reservados.'}
            </p>
            {errorCambio && <Alerta tipo="error" titulo="No se pudo cambiar el estado">{errorCambio}</Alerta>}
          </>
        )}
      </Modal>
    </div>
  );
}
