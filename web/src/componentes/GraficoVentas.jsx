import { cargarVentasPorMes } from '../servicios/ventasPorMes.js'
import { PESOS, pesosAbreviados } from '../servicios/formato.js'
import { useDatos } from '../hooks/useDatos.js'
import TarjetaSeccion from './comun/TarjetaSeccion.jsx'
import '../estilos/graficas.css'

// Lienzo fijo del SVG: el navegador lo estira (preserveAspectRatio="none"), por eso el texto y los puntos
// no van dentro: el texto es HTML y el punto es un trazo de largo cero con grosor que no se escala.
const ANCHO = 600
const ALTO = 200
const MARCAS = 4

const redondear = (n) => Math.round(n * 100) / 100

/**
 * Ventas netas de los últimos meses (línea y área). Pide sus propios datos y maneja su propio error,
 * de modo que si falla no tumba el panel.
 *
 * La escala siempre incluye el 0 (el neto puede ser negativo si hubo más devoluciones que ventas).
 * Para quien no ve el dibujo: una tabla oculta con el neto de cada mes y un `<title>` en cada punto.
 */
export default function GraficoVentas({ cargar = cargarVentasPorMes }) {
  const { datos, cargando, error, recargar } = useDatos(cargar)
  const titulo = 'Rendimiento de ventas'
  const descripcion = 'Ventas netas de los últimos 6 meses'

  if (cargando && !datos) {
    return (
      <TarjetaSeccion className="grafico-ventas" titulo={titulo} descripcion={descripcion} aria-busy="true">
        <div className="grafico-ventas-esqueleto" aria-hidden="true" />
        <p className="oculto-visualmente" role="status">Cargando ventas…</p>
      </TarjetaSeccion>
    )
  }

  if (error || !datos) {
    return (
      <TarjetaSeccion className="grafico-ventas" titulo={titulo} descripcion={descripcion}>
        <p className="grafica-error" role="alert">No se pudo cargar la gráfica de ventas.</p>
        <button type="button" className="boton secundario" onClick={recargar}>Reintentar</button>
      </TarjetaSeccion>
    )
  }

  const netos = datos.map((m) => Number(m.neto))
  if (netos.every((n) => n === 0)) {
    return (
      <TarjetaSeccion className="grafico-ventas" titulo={titulo} descripcion={descripcion}>
        <p className="grafica-vacio">Todavía no hay ventas en estos meses</p>
      </TarjetaSeccion>
    )
  }

  const total = netos.reduce((suma, n) => suma + n, 0)
  const min = Math.min(0, ...netos)
  const techo = Math.max(0, ...netos)
  const max = techo === min ? min + 1 : techo
  const yDe = (neto) => redondear(ALTO - ((neto - min) / (max - min)) * ALTO)
  const xDe = (i) => redondear((i / Math.max(datos.length - 1, 1)) * ANCHO)
  const puntos = netos.map((n, i) => ({ x: xDe(i), y: yDe(n) }))
  const linea = puntos.map((p, i) => `${i === 0 ? 'M' : 'L'}${p.x} ${p.y}`).join(' ')
  const yCero = yDe(0)
  const area = `${linea} L${puntos[puntos.length - 1].x} ${yCero} L${puntos[0].x} ${yCero} Z`
  const marcas = Array.from({ length: MARCAS }, (_, i) => ({
    valor: min + ((max - min) * i) / (MARCAS - 1),
    y: redondear(ALTO - (i / (MARCAS - 1)) * ALTO),
  }))

  return (
    <TarjetaSeccion className="grafico-ventas" titulo={titulo} descripcion={descripcion}>
      <p className="grafico-ventas-total">
        <strong>{pesosAbreviados(total)}</strong>
        <span>{PESOS.format(total)}</span>
      </p>
      <div className="grafico-ventas-cuerpo">
        <div className="grafico-ventas-eje" aria-hidden="true">
          {marcas.map((m) => (
            <span key={m.y} className="grafico-ventas-marca" style={{ top: `${(m.y / ALTO) * 100}%` }}>
              {pesosAbreviados(m.valor)}
            </span>
          ))}
        </div>
        <div className="grafico-ventas-plano">
          <svg viewBox={`0 0 ${ANCHO} ${ALTO}`} preserveAspectRatio="none" className="grafico-ventas-svg" aria-hidden="true">
            {marcas.map((m) => (
              <line key={m.y} x1="0" x2={ANCHO} y1={m.y} y2={m.y} className="grafico-ventas-rejilla" />
            ))}
            {min < 0 && <line x1="0" x2={ANCHO} y1={yCero} y2={yCero} className="grafico-ventas-cero" />}
            <path d={area} className="grafico-ventas-area" />
            <path d={linea} className="grafico-ventas-linea" />
            {datos.map((m, i) => (
              <g key={m.clave}>
                <title>{`${m.etiqueta}: ${PESOS.format(netos[i])}`}</title>
                <path d={`M${puntos[i].x} ${puntos[i].y}h0`} className="grafico-ventas-halo" />
                <path d={`M${puntos[i].x} ${puntos[i].y}h0`} className="grafico-ventas-punto" />
              </g>
            ))}
          </svg>
          <div className="grafico-ventas-meses" aria-hidden="true">
            {datos.map((m, i) => (
              <span
                key={m.clave}
                className={['grafico-ventas-mes', i === 0 && 'grafico-ventas-mes--primero', i === datos.length - 1 && 'grafico-ventas-mes--ultimo'].filter(Boolean).join(' ')}
                style={{ left: `${(puntos[i].x / ANCHO) * 100}%` }}
              >
                {m.etiqueta}
              </span>
            ))}
          </div>
        </div>
      </div>
      <table className="oculto-visualmente">
        <caption>Ventas por mes</caption>
        <thead><tr><th scope="col">Mes</th><th scope="col">Ventas netas</th></tr></thead>
        <tbody>
          {datos.map((m, i) => (
            <tr key={m.clave}><th scope="row">{m.etiqueta}</th><td>{PESOS.format(netos[i])}</td></tr>
          ))}
        </tbody>
      </table>
    </TarjetaSeccion>
  )
}
