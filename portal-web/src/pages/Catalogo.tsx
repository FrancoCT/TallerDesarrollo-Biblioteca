import { useEffect, useState, type FormEvent } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { Bookmark, BookmarkCheck, MapPin, RotateCcw, Search, SearchX } from 'lucide-react';
import { mensajeDe } from '../api/cliente';
import { buscarLibros, listarCategorias, reservar } from '../api/servicios';
import type { LibroCatalogo, ReservaCreada } from '../api/tipos';
import Portada from '../components/Portada';
import { Alerta, Boton, CampoTexto, Cargando, EstadoVacio, Insignia, Modal, Paginacion } from '../components/ui';
import { fechaHora, plural } from '../utils/formato';
import { useCarga } from '../utils/useCarga';
import estilos from './Catalogo.module.css';

const MINIMO_BUSQUEDA = 3;
/** RN09: plazo para recoger una reserva (HORAS_PARA_RECOGER en ms-prestamos) */
const HORAS_PARA_RECOGER = 48;

function TarjetaLibro({ libro, alReservar }: { libro: LibroCatalogo; alReservar: (l: LibroCatalogo) => void }) {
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
              className={estilos.reservar}
              icono={<Bookmark aria-hidden="true" />}
              onClick={() => alReservar(libro)}
              aria-label={`Reservar ${libro.titulo}`}
            >
              Reservar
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

  // Reserva en curso
  const [elegido, setElegido] = useState<LibroCatalogo | null>(null);
  const [reservando, setReservando] = useState(false);
  const [errorReserva, setErrorReserva] = useState<string | null>(null);
  const [reserva, setReserva] = useState<ReservaCreada | null>(null);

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

  function abrirReserva(libro: LibroCatalogo) {
    setElegido(libro);
    setReserva(null);
    setErrorReserva(null);
  }

  function cerrarReserva() {
    setElegido(null);
    if (reserva) libros.recargar(); // el stock cambió
  }

  async function confirmarReserva() {
    if (!elegido) return;
    setReservando(true);
    setErrorReserva(null);
    try {
      setReserva(await reservar(elegido.isbn));
    } catch (e) {
      setErrorReserva(mensajeDe(e));
    } finally {
      setReservando(false);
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
                <TarjetaLibro key={l.libCodigo} libro={l} alReservar={abrirReserva} />
              ))}
            </div>
          )}

          <Paginacion pagina={resultado.pagina} totalPaginas={resultado.totalPaginas} alCambiar={(p) => cambiar({ pagina: p })} />
        </>
      )}

      <Modal
        abierto={elegido !== null}
        titulo={reserva ? 'Reserva registrada' : 'Confirmar reserva'}
        icono={reserva ? <BookmarkCheck /> : <Bookmark />}
        alCerrar={cerrarReserva}
        bloqueado={reservando}
        acciones={
          reserva ? (
            <>
              <Boton variante="secundario" onClick={cerrarReserva}>Seguir buscando</Boton>
              <Boton a="/mis-reservas">Ver mis reservas</Boton>
            </>
          ) : (
            <>
              <Boton variante="secundario" onClick={cerrarReserva} disabled={reservando}>Cancelar</Boton>
              <Boton onClick={confirmarReserva} cargando={reservando}>{reservando ? 'Reservando…' : 'Confirmar reserva'}</Boton>
            </>
          )
        }
      >
        {elegido && !reserva && (
          <>
            <p>
              Vas a reservar <strong>{elegido.titulo}</strong> de {elegido.autor}.
            </p>
            <div className={estilos.plazo}>
              <p>Tendrás <strong>{HORAS_PARA_RECOGER} horas</strong> para recogerlo en la biblioteca.</p>
              <p className={estilos.ubicacion}>
                <MapPin aria-hidden="true" /> Ubicación: {elegido.ubicacion}
              </p>
            </div>
            <p className="texto-secundario">Si no lo recoges a tiempo, la reserva vence y el ejemplar vuelve al catálogo.</p>
            {errorReserva && <Alerta tipo="error" titulo="No se pudo reservar">{errorReserva}</Alerta>}
          </>
        )}
        {reserva && (
          <>
            <Alerta tipo="exito" titulo={`Código de reserva ${reserva.numero}`}>
              Presenta este código en el mostrador para recoger tu libro.
            </Alerta>
            <dl className={estilos.detalle}>
              <dt>Libro</dt>
              <dd>{reserva.tituloLibro}</dd>
              <dt>Recoger hasta</dt>
              <dd><strong>{fechaHora(reserva.fechaLimite)}</strong></dd>
              <dt>Ubicación</dt>
              <dd>{reserva.ubicacion}</dd>
            </dl>
            <p className="texto-secundario">
              También la verás en <Link to="/mis-reservas">Mis reservas</Link>.
            </p>
          </>
        )}
      </Modal>
    </div>
  );
}
