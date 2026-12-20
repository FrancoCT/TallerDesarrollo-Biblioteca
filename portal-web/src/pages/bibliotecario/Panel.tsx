import { Link } from 'react-router-dom';
import { BookPlus, CalendarX, ChartBar, ConciergeBell, RotateCcw, UserPlus, type LucideIcon } from 'lucide-react';
import { listarVencidos, masPrestados } from '../../api/servicios';
import { useSesion } from '../../auth/AuthContext';
import { Alerta, Boton, Cargando, EstadoVacio, Tarjeta } from '../../components/ui';
import { haceDias, hoyLargo, hoyLima, plural, primerNombre, saludo } from '../../utils/formato';
import { useCarga } from '../../utils/useCarga';
import estilos from './Panel.module.css';

/** Rango del resumen de más prestados (el mismo valor inicial que en Reportes) */
export const DIAS_REPORTE = 90;

const ACCESOS: { a: string; texto: string; detalle: string; icono: LucideIcon }[] = [
  { a: '/mostrador', texto: 'Atender en mostrador', detalle: 'Préstamos, devoluciones y entrega de reservas', icono: ConciergeBell },
  { a: '/gestion/libros?nuevo=1', texto: 'Registrar libro', detalle: 'Agregar un título al catálogo', icono: BookPlus },
  { a: '/gestion/usuarios?nuevo=1', texto: 'Registrar usuario', detalle: 'Alta de un alumno, docente o bibliotecario', icono: UserPlus },
];

export default function Panel() {
  const { usuario } = useSesion();
  const vencidos = useCarga(listarVencidos, []);
  const ranking = useCarga(() => masPrestados(haceDias(DIAS_REPORTE), hoyLima()), []);
  const cantidad = vencidos.datos?.length ?? 0;

  return (
    <div className={estilos.pagina}>
      <header>
        <h2 className={estilos.saludo}>{saludo()}, {primerNombre(usuario.nombre)}</h2>
        <p className="texto-secundario">Hoy es {hoyLargo()}.</p>
      </header>

      <nav className={estilos.accesos} aria-label="Accesos rápidos">
        {/* El primero (mostrador) es la acción principal del día: va destacado en verde 700 */}
        {ACCESOS.map(({ a, texto, detalle, icono: Icono }, i) => (
          <Link key={a} to={a} className={i === 0 ? `${estilos.acceso} ${estilos.accesoPrincipal}` : estilos.acceso}>
            <span className={estilos.accesoIcono} aria-hidden="true"><Icono /></span>
            <span className={estilos.accesoTexto}>
              <span className={estilos.accesoTitulo}>{texto}</span>
              <span className={estilos.accesoDetalle}>{detalle}</span>
            </span>
          </Link>
        ))}
      </nav>

      <div className={estilos.resumen}>
        <Tarjeta titulo="Préstamos vencidos" icono={<CalendarX />} className={estilos.tarjeta}>
          {vencidos.cargando && <Cargando tipo="lineas" cantidad={2} />}
          {vencidos.error && (
            <Alerta tipo="error" accion={<Boton tamano="sm" variante="secundario" icono={<RotateCcw aria-hidden="true" />} onClick={vencidos.recargar}>Reintentar</Boton>}>
              {vencidos.error}
            </Alerta>
          )}
          {vencidos.datos && (
            <>
              <p className={cantidad > 0 ? `${estilos.numero} ${estilos.rojo}` : estilos.numero}>{cantidad}</p>
              <p className="texto-secundario">
                {cantidad > 0 ? `${plural(cantidad, 'préstamo pasó', 'préstamos pasaron')} su fecha de vencimiento.` : 'No existen préstamos vencidos.'}
              </p>
              <Link to="/vencidos" className={estilos.enlace}>Ver vencidos</Link>
            </>
          )}
        </Tarjeta>

        <Tarjeta titulo="Libros más prestados" icono={<ChartBar />} className={estilos.tarjeta}>
          <p className={estilos.periodo}>Últimos {DIAS_REPORTE} días</p>
          {ranking.cargando && <Cargando tipo="lineas" cantidad={3} />}
          {ranking.error && <Alerta tipo="error">{ranking.error}</Alerta>}
          {ranking.datos && ranking.datos.length === 0 && (
            <EstadoVacio sencillo icono={<ChartBar />} titulo="Sin préstamos en el periodo" />
          )}
          {ranking.datos && ranking.datos.length > 0 && (
            <ol className={estilos.ranking}>
              {ranking.datos.slice(0, 3).map((l, i) => (
                <li key={l.libCodigo}>
                  <span className={estilos.puesto}>{i + 1}</span>
                  <span className={estilos.tituloLibro}>{l.titulo}</span>
                  <span className={estilos.veces}>{plural(l.veces, 'préstamo', 'préstamos')}</span>
                </li>
              ))}
            </ol>
          )}
          <Link to="/reportes" className={estilos.enlace}>Ver reporte completo</Link>
        </Tarjeta>
      </div>
    </div>
  );
}
