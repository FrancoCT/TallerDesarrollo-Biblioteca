import { Link } from 'react-router-dom';
import { BookMarked, CalendarClock, Clock, Library, RotateCcw } from 'lucide-react';
import { obtenerMisPrestamos } from '../api/servicios';
import type { PrestamoItem } from '../api/tipos';
import { useSesion } from '../auth/AuthContext';
import { DIAS_VENCE_PRONTO } from '../components/Estados';
import { Alerta, Boton, Cargando, EstadoVacio, Insignia, Tarjeta } from '../components/ui';
import { diasHasta, fecha, fechaHora, hoyLargo, plural, primerNombre } from '../utils/formato';
import { useCarga } from '../utils/useCarga';
import estilos from './Inicio.module.css';

function textoVencimiento(dias: number): string {
  if (dias < -1) return `Venció hace ${-dias} días`;
  if (dias === -1) return 'Venció ayer';
  if (dias === 0) return 'Vence hoy';
  if (dias === 1) return 'Vence mañana';
  return `Vence en ${dias} días`;
}

function ProximoVencimiento({ prestamo, vence }: { prestamo: PrestamoItem; vence: string }) {
  const dias = diasHasta(vence);
  // Rojo si ya venció; amarillo si vence en 2 días o menos; verde si hay tiempo
  const tono = prestamo.vencido || dias < 0 ? 'rojo' : dias <= DIAS_VENCE_PRONTO ? 'amarillo' : 'verde';
  return (
    <div className={`${estilos.vencimiento} ${estilos[tono]}`}>
      <p className={estilos.libro}>{prestamo.titulo}</p>
      <p className={estilos.fechaGrande}>{fecha(vence)}</p>
      <Insignia tono={tono}>{textoVencimiento(dias)}</Insignia>
    </div>
  );
}

export default function Inicio() {
  const { usuario } = useSesion();
  const { datos, error, cargando, recargar } = useCarga(() => obtenerMisPrestamos(usuario.usuCodigo), [usuario.usuCodigo]);

  const activos = datos?.prestamos.filter((p) => p.estado === 'ACTIVO') ?? [];
  const proximo = [...activos].sort((a, b) => (a.fechaVencimiento ?? '').localeCompare(b.fechaVencimiento ?? ''))[0];
  const vencidos = activos.filter((p) => p.vencido).length;
  const porRecoger = datos?.prestamos.filter((p) => p.estado === 'SOLICITADO') ?? [];
  const sancion = datos?.sanciones.find((s) => s.vigente);

  return (
    <div className={estilos.pagina}>
      <header>
        <h2 className={estilos.saludo}>Hola, {primerNombre(usuario.nombre)}</h2>
        <p className="texto-secundario">Hoy es {hoyLargo()}. Este es el resumen de tu actividad en la biblioteca.</p>
      </header>

      {cargando && !datos && <Cargando tipo="resumen" cantidad={3} etiqueta="Cargando tu resumen…" />}

      {error && (
        <Alerta
          tipo="error"
          titulo="No pudimos cargar tu resumen"
          accion={<Boton variante="secundario" tamano="sm" icono={<RotateCcw aria-hidden="true" />} onClick={recargar}>Reintentar</Boton>}
        >
          {error}
        </Alerta>
      )}

      {datos && (
        <>
          {(sancion || datos.habilitadoDesde) && (
            <Alerta tipo="aviso" titulo="Tienes una sanción activa">
              {sancion && <>Tu sanción termina el {fecha(sancion.fechaFin)}. </>}
              {datos.habilitadoDesde && <>Podrás pedir préstamos nuevamente desde el {fecha(datos.habilitadoDesde)}.</>}
              {sancion?.motivo && <span className={estilos.motivo}>Motivo: {sancion.motivo}</span>}
            </Alerta>
          )}

          <div className={estilos.resumen}>
            <Tarjeta titulo="Préstamos activos" icono={<BookMarked />}>
              <p className={estilos.numero}>
                {datos.prestamosActivos}
                <span className={estilos.deTotal}> de {datos.limite}</span>
              </p>
              <p className="texto-secundario">
                Puedes tener hasta {plural(datos.limite, 'libro', 'libros')} a la vez
                {datos.solicitudesPendientes > 0 && <>, contando {plural(datos.solicitudesPendientes, 'libro por recoger', 'libros por recoger')}</>}.
              </p>
              {/* CU-03 paso 4: el resumen también indica los préstamos vencidos */}
              {vencidos > 0 ? (
                <Insignia tono="rojo">{plural(vencidos, 'préstamo vencido', 'préstamos vencidos')}</Insignia>
              ) : (
                <p className="texto-secundario">Sin préstamos vencidos.</p>
              )}
              <Link to="/mis-prestamos" className={estilos.enlace}>Ver mis préstamos</Link>
            </Tarjeta>

            <Tarjeta titulo="Próximo vencimiento" icono={<CalendarClock />}>
              {proximo?.fechaVencimiento ? (
                <ProximoVencimiento prestamo={proximo} vence={proximo.fechaVencimiento} />
              ) : (
                <EstadoVacio sencillo icono={<CalendarClock />} titulo="Sin vencimientos" mensaje="No tienes préstamos activos." />
              )}
            </Tarjeta>

            <Tarjeta titulo="Por recoger" icono={<Clock />}>
              {porRecoger.length > 0 ? (
                <>
                  <ul className={estilos.porRecoger}>
                    {porRecoger.map((p) => (
                      <li key={p.preCodigo}>
                        <span className={estilos.codigo}>{p.codigoRecojo}</span>
                        <span className={estilos.libro}>{p.titulo}</span>
                        {p.fechaLimiteRecojo && <Insignia tono="amarillo">Recoger hasta el {fechaHora(p.fechaLimiteRecojo)}</Insignia>}
                      </li>
                    ))}
                  </ul>
                  <Link to="/mis-prestamos" className={estilos.enlace}>Ver mis préstamos</Link>
                </>
              ) : (
                <EstadoVacio
                  sencillo
                  icono={<Clock />}
                  titulo="Nada por recoger"
                  accion={<Boton variante="secundario" tamano="sm" a="/catalogo" icono={<Library aria-hidden="true" />}>Ir al catálogo</Boton>}
                />
              )}
            </Tarjeta>
          </div>
        </>
      )}
    </div>
  );
}
