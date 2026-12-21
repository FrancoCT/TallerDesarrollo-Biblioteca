import { useEffect, useState, type FormEvent } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { Bookmark, BookmarkCheck, MapPin, RotateCcw, Search, SearchX } from 'lucide-react';
import { mensajeDe } from '../api/cliente';
import { buscarLibros, listarCategorias, solicitarLibro } from '../api/servicios';
import type { LibroCatalogo, SolicitudCreada } from '../api/tipos';
import Portada from '../components/Portada';
import { Alerta, Boton, CampoTexto, Cargando, EstadoVacio, Insignia, Modal, Paginacion } from '../components/ui';
import { fechaHora, plural } from '../utils/formato';
import { useCarga } from '../utils/useCarga';
import estilos from './Catalogo.module.css';

const MINIMO_BUSQUEDA = 3;
/** RN09: plazo para recoger un libro solicitado (HORAS_PARA_RECOGER en ms-prestamos) */
const HORAS_PARA_RECOGER = 48;

function TarjetaLibro({ libro, alSolicitar }: { libro: LibroCatalogo; alSolicitar: (l: LibroCatalogo) => void }) {
  const hayStock = libro.stockDisponible > 0;
  return (
    <article className={estilos.libro}>
      <Portada titulo={libro.titulo} codigo={libro.libCodigo} />
      <div className={estilos.datos}>
        <h3 className={estilos.titulo}>{libro.titulo}</h3>
        {/* Máximo 2 líneas; el nombre completo queda en el title */}
        <p className={estilos.autor} title={libro.autor}>{libro.autor}</p>
        <p className={estilos.editorial}>{libro.editorial} · {libro.anio}</p>
        {/* CU-02 paso 4: el ISBN también se muestra en cada resultado */}
        <p className={estilos.editorial}>ISBN {libro.isbn}</p>
        {/* Siempre al fondo de la tarjeta: los botones de una fila quedan alineados */}
        <div className={estilos.pie}>
          <div className={estilos.etiquetas}>
            {hayStock ? (
              <Insignia tono="verde">{libro.disponibles} disponibles</Insignia>
            ) : (
              <Insignia tono="rojo">Agotado</Insignia>
            )}
            <span className={estilos.ubicacion} title="Ubicación en la biblioteca">
              <MapPin aria-hidden="true" />
              <span className="solo-lectores">Ubicación: </span>
              {libro.ubicacion}
            </span>
          </div>
          {hayStock && (
            <Boton
              variante="secundario"
              tamano="sm"
              className={estilos.solicitar}
              icono={<Bookmark aria-hidden="true" />}
              onClick={() => alSolicitar(libro)}
              aria-label={`Solicitar ${libro.titulo}`}
            >
              Solicitar
            </Boton>
          )}
        </div>
      </div>
    </article>
  );
}

export default function Catalogo() {
  const [params, setParams] = useSearchParams();
  const q = params.get('q') ?? '';
  const categoria = params.get('categoria') ? Number(params.get('categoria')) : null;
  const pagina = Math.max(0, Number(params.get('pagina') ?? 0) || 0);

  const [texto, setTexto] = useState(q);
  const [errorBusqueda, setErrorBusqueda] = useState<string | undefined>();

  // Solicitud en curso
  const [elegido, setElegido] = useState<LibroCatalogo | null>(null);
  const [enviando, setEnviando] = useState(false);
  const [errorSolicitud, setErrorSolicitud] = useState<string | null>(null);
  const [solicitud, setSolicitud] = useState<SolicitudCreada | null>(null);

  const categorias = useCarga(listarCategorias, []);
  const libros = useCarga(() => buscarLibros(q, categoria, pagina), [q, categoria, pagina]);

  useEffect(() => setTexto(q), [q]);

  function cambiar(nuevos: { q?: string; categoria?: number | null; pagina?: number }) {
    const siguiente = new URLSearchParams();
    const nq = nuevos.q ?? q;
    const ncat = nuevos.categoria === undefined ? categoria : nuevos.categoria;
    const npag = nuevos.pagina ?? 0;
    if (nq) siguiente.set('q', nq);
    if (ncat !== null) siguiente.set('categoria', String(ncat));
    if (npag > 0) siguiente.set('pagina', String(npag));
    setParams(siguiente);
  }

  function buscar(e: FormEvent) {
    e.preventDefault();
    const limpio = texto.trim();
    // Se valida antes de llamar al backend (que respondería 400 TEXTO_MUY_CORTO)
    if (limpio.length > 0 && limpio.length < MINIMO_BUSQUEDA) {
      setErrorBusqueda(`Escribe al menos ${MINIMO_BUSQUEDA} caracteres para buscar.`);
      return;
    }
    setErrorBusqueda(undefined);
    cambiar({ q: limpio });
  }

  function abrirSolicitud(libro: LibroCatalogo) {
    setElegido(libro);
    setSolicitud(null);
    setErrorSolicitud(null);
  }

  function cerrarSolicitud() {
    setElegido(null);
    if (solicitud) libros.recargar(); // el stock cambió
  }

  async function confirmarSolicitud() {
    if (!elegido) return;
    setEnviando(true);
    setErrorSolicitud(null);
    try {
      setSolicitud(await solicitarLibro(elegido.isbn));
    } catch (e) {
      setErrorSolicitud(mensajeDe(e));
    } finally {
      setEnviando(false);
    }
  }

  const resultado = libros.datos;

  return (
    <div className={estilos.pagina}>
      <form onSubmit={buscar} className={estilos.buscador} role="search" noValidate>
        <CampoTexto
          etiqueta="Buscar en el catálogo"
          grande
          type="search"
          placeholder="Título, autor o ISBN"
          icono={<Search />}
          value={texto}
          onChange={(e) => {
            setTexto(e.target.value);
            if (errorBusqueda) setErrorBusqueda(undefined);
          }}
          error={errorBusqueda}
          ayuda={errorBusqueda ? undefined : `Escribe al menos ${MINIMO_BUSQUEDA} caracteres. Deja el campo vacío para ver todos los libros.`}
          className={estilos.campo}
        />
        <Boton type="submit" className={estilos.botonBuscar} icono={<Search aria-hidden="true" />}>Buscar</Boton>
      </form>

      {categorias.datos && categorias.datos.length > 0 && (
        <div className={estilos.chips} role="group" aria-label="Filtrar por categoría">
          <button
            type="button"
            className={estilos.chip}
            aria-pressed={categoria === null}
            onClick={() => cambiar({ categoria: null })}
          >
            Todas
          </button>
          {categorias.datos.map((c) => (
            <button
              key={c.catCodigo}
              type="button"
              className={estilos.chip}
              aria-pressed={categoria === c.catCodigo}
              onClick={() => cambiar({ categoria: c.catCodigo })}
            >
              {c.nombre}
            </button>
          ))}
        </div>
      )}

      {libros.error && (
        <Alerta
          tipo="error"
          titulo="No pudimos cargar el catálogo"
          accion={<Boton variante="secundario" tamano="sm" icono={<RotateCcw aria-hidden="true" />} onClick={libros.recargar}>Reintentar</Boton>}
        >
          {libros.error}
        </Alerta>
      )}

      {libros.cargando && <Cargando tipo="libros" cantidad={4} etiqueta="Buscando libros…" />}

      {!libros.cargando && resultado && (
        <>
          <p className={estilos.conteo} aria-live="polite">
            {plural(resultado.totalElementos, 'libro encontrado', 'libros encontrados')}
            {q && <> para «{q}»</>}
          </p>

          {resultado.contenido.length === 0 ? (
            <EstadoVacio
              icono={<SearchX />}
              titulo="No se encontraron libros con ese criterio"
              mensaje={q ? `Sin resultados para «${q}». Prueba con otra palabra del título, el autor o el ISBN.` : 'No hay libros en esta categoría.'}
              accion={<Boton variante="secundario" onClick={() => { setTexto(''); cambiar({ q: '', categoria: null }); }}>Ver todo el catálogo</Boton>}
            />
          ) : (
            <div className={estilos.resultados}>
              {resultado.contenido.map((l) => (
                <TarjetaLibro key={l.libCodigo} libro={l} alSolicitar={abrirSolicitud} />
              ))}
            </div>
          )}

          <Paginacion pagina={resultado.pagina} totalPaginas={resultado.totalPaginas} alCambiar={(p) => cambiar({ pagina: p })} />
        </>
      )}

      <Modal
        abierto={elegido !== null}
        titulo={solicitud ? 'Solicitud registrada' : 'Solicitar libro'}
        icono={solicitud ? <BookmarkCheck /> : <Bookmark />}
        alCerrar={cerrarSolicitud}
        bloqueado={enviando}
        acciones={
          solicitud ? (
            <>
              <Boton variante="secundario" onClick={cerrarSolicitud}>Seguir buscando</Boton>
              <Boton a="/mis-prestamos">Ver mis préstamos</Boton>
            </>
          ) : (
            <>
              <Boton variante="secundario" onClick={cerrarSolicitud} disabled={enviando}>Cancelar</Boton>
              <Boton onClick={confirmarSolicitud} cargando={enviando}>{enviando ? 'Solicitando…' : 'Confirmar solicitud'}</Boton>
            </>
          )
        }
      >
        {elegido && !solicitud && (
          <>
            <p>
              Vas a solicitar <strong>{elegido.titulo}</strong> de {elegido.autor}. Apartamos un ejemplar para ti.
            </p>
            <div className={estilos.plazo}>
              <p>Tendrás <strong>{HORAS_PARA_RECOGER} horas</strong> para recogerlo en la biblioteca.</p>
              <p className={estilos.ubicacion}>
                <MapPin aria-hidden="true" /> Ubicación: {elegido.ubicacion}
              </p>
            </div>
            <p className="texto-secundario">
              El plazo del préstamo empieza cuando lo recoges. Si no lo recoges a tiempo, el ejemplar vuelve al catálogo.
            </p>
            {errorSolicitud && <Alerta tipo="error" titulo="No se pudo solicitar">{errorSolicitud}</Alerta>}
          </>
        )}
        {solicitud && (
          <>
            <Alerta tipo="exito" titulo={`Código de recojo ${solicitud.codigoRecojo}`}>
              Muestra este código y tu carné o DNI en el mostrador para recoger tu libro.
            </Alerta>
            <dl className={estilos.detalle}>
              <dt>Libro</dt>
              <dd>{solicitud.tituloLibro}</dd>
              <dt>Recoger hasta</dt>
              <dd><strong>{fechaHora(solicitud.fechaLimiteRecojo)}</strong></dd>
              <dt>Ubicación</dt>
              <dd>{solicitud.ubicacion}</dd>
            </dl>
            <p className="texto-secundario">
              También lo verás en <Link to="/mis-prestamos">Mis préstamos</Link>, pestaña «Por recoger».
            </p>
          </>
        )}
      </Modal>
    </div>
  );
}
