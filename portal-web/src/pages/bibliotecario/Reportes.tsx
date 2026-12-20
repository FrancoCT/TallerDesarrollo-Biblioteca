import { useState, type FormEvent } from 'react';
import { ChartBar, Printer } from 'lucide-react';
import { masPrestados } from '../../api/servicios';
import { Alerta, Boton, CampoTexto, Cargando, EstadoVacio, GraficoBarras, Tabla, Tarjeta, type Columna } from '../../components/ui';
import type { MasPrestado } from '../../api/tipos';
import { fecha, haceDias, hoyLima, plural } from '../../utils/formato';
import { useCarga } from '../../utils/useCarga';
import { DIAS_REPORTE } from './Panel';
import estilos from './Gestion.module.css';
import propios from './Reportes.module.css';

interface Rango {
  desde: string;
  hasta: string;
}

export default function Reportes() {
  const [rango, setRango] = useState<Rango>({ desde: haceDias(DIAS_REPORTE), hasta: hoyLima() });
  const [borrador, setBorrador] = useState<Rango>(rango);
  const [errorRango, setErrorRango] = useState<string>();
  const { datos, error, cargando } = useCarga(() => masPrestados(rango.desde, rango.hasta), [rango.desde, rango.hasta]);

  function consultar(e: FormEvent) {
    e.preventDefault();
    if (!borrador.desde || !borrador.hasta) {
      setErrorRango('Indica las dos fechas.');
      return;
    }
    // El backend respondería 400 RANGO_FECHAS
    if (borrador.desde > borrador.hasta) {
      setErrorRango('La fecha inicial no puede ser posterior a la final.');
      return;
    }
    setErrorRango(undefined);
    setRango(borrador);
  }

  const columnas: Columna<MasPrestado & { puesto: number }>[] = [
    { clave: 'puesto', titulo: 'Puesto', celda: (f) => f.puesto },
    { clave: 'libro', titulo: 'Libro', celda: (f) => f.titulo, principal: true },
    { clave: 'veces', titulo: 'Préstamos', alinear: 'derecha', celda: (f) => f.veces },
  ];
  const filas = (datos ?? []).map((f, i) => ({ ...f, puesto: i + 1 }));

  return (
    <div className={estilos.pagina}>
      <form onSubmit={consultar} noValidate className={`${estilos.herramientas} no-imprimir`}>
        <CampoTexto
          etiqueta="Desde"
          type="date"
          value={borrador.desde}
          max={hoyLima()}
          onChange={(e) => setBorrador((r) => ({ ...r, desde: e.target.value }))}
          error={errorRango}
          className={estilos.filtro}
        />
        <CampoTexto
          etiqueta="Hasta"
          type="date"
          value={borrador.hasta}
          max={hoyLima()}
          onChange={(e) => setBorrador((r) => ({ ...r, hasta: e.target.value }))}
          className={estilos.filtro}
        />
        <Boton type="submit" variante="secundario">Consultar</Boton>
        <Boton className={estilos.accionPrincipal} icono={<Printer aria-hidden="true" />} onClick={() => window.print()} disabled={!datos || datos.length === 0}>
          Imprimir
        </Boton>
      </form>

      <Tarjeta className={propios.reporte}>
        <header className={propios.cabecera}>
          <h2>Libros más prestados</h2>
          <p className="texto-secundario">Del {fecha(rango.desde)} al {fecha(rango.hasta)}</p>
        </header>

        {cargando && <Cargando tipo="lineas" cantidad={5} etiqueta="Calculando el reporte…" />}
        {error && <Alerta tipo="error" titulo="No se pudo generar el reporte">{error}</Alerta>}
        {!cargando && datos && datos.length === 0 && (
          <EstadoVacio sencillo icono={<ChartBar />} titulo="No hay resultados" mensaje="No existen préstamos registrados en el periodo seleccionado. Prueba con un rango de fechas más amplio." />
        )}
        {!cargando && datos && datos.length > 0 && (
          <>
            <GraficoBarras
              descripcion={`Libros más prestados del ${fecha(rango.desde)} al ${fecha(rango.hasta)}`}
              barras={datos.map((f) => ({ clave: f.libCodigo, etiqueta: f.titulo, valor: f.veces }))}
              unidad={(v) => (v === 1 ? 'préstamo' : 'préstamos')}
            />
            <p className={estilos.nota}>
              {plural(datos.length, 'libro', 'libros')} · {plural(datos.reduce((s, f) => s + f.veces, 0), 'préstamo', 'préstamos')} en total
            </p>
            <Tabla descripcion="Detalle del reporte" columnas={columnas} filas={filas} claveFila={(f) => f.libCodigo} />
          </>
        )}
      </Tarjeta>
    </div>
  );
}
