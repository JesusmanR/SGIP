import { Link } from 'react-router'
import { NUMERO } from '../servicios/formato.js'
import Icono from './comun/Icono.jsx'
import TarjetaSeccion from './comun/TarjetaSeccion.jsx'
import '../estilos/graficas.css'

const TAMANO = 142
const GROSOR = 22
const RADIO = (TAMANO - GROSOR) / 2
const CIRCUNFERENCIA = 2 * Math.PI * RADIO
const HUECO = 2 // px de tarjeta entre arcos

const ROTULOS = [
  { clave: 'disponible', texto: 'Disponible' },
  { clave: 'baja', texto: 'Existencia baja' },
  { clave: 'agotado', texto: 'Agotado' },
]

const entero = (n) => Math.max(0, Math.trunc(Number(n) || 0))

/**
 * Reparte las referencias activas en disponible / existencia baja / agotado. Las cifras del servidor
 * pueden ser incoherentes (críticas + agotadas > activas): disponible se acota a 0. Los porcentajes
 * son enteros por el método del mayor resto, así que suman exactamente 100 cuando hay algo que repartir.
 */
export function partesDelInventario({ referenciasActivas, enExistenciaCritica, agotadas } = {}) {
  const baja = entero(enExistenciaCritica)
  const agotado = entero(agotadas)
  const disponible = Math.max(0, entero(referenciasActivas) - baja - agotado)
  const cantidades = [disponible, baja, agotado]
  const total = cantidades.reduce((s, c) => s + c, 0)
  const porcentajes = cantidades.map(() => 0)
  if (total > 0) {
    const exactos = cantidades.map((c) => (c * 100) / total)
    const pisos = exactos.map(Math.floor)
    let faltan = 100 - pisos.reduce((s, p) => s + p, 0)
    const orden = exactos.map((e, i) => ({ i, resto: e - pisos[i] })).sort((a, b) => b.resto - a.resto || a.i - b.i)
    pisos.forEach((p, i) => { porcentajes[i] = p })
    for (const { i } of orden) {
      if (faltan <= 0) break
      porcentajes[i] += 1
      faltan -= 1
    }
  }
  return ROTULOS.map((r, i) => ({ ...r, cantidad: cantidades[i], porcentaje: porcentajes[i] }))
}

/** Anillo del estado del inventario. No pide nada: recibe `cifras` de api.panel(). */
// Un arco nunca baja de esto: una parte diminuta (1 de 1000) debe seguir viéndose.
const TRAZO_MINIMO = 1.5

export default function AnilloInventario({ cifras: recibidas }) {
  const cifras = recibidas ?? {}
  const partes = partesDelInventario(cifras)
  const total = partes.reduce((s, p) => s + p.cantidad, 0)
  const titulo = 'Estado del inventario'
  const descripcion = 'Referencias según su existencia'

  if (total === 0) {
    return (
      <TarjetaSeccion className="anillo" titulo={titulo} descripcion={descripcion}>
        <p className="anillo-vacio">Aún no hay referencias</p>
        <Link className="boton secundario anillo-enlace" to="/catalogo">Ver inventario completo <Icono nombre="arrow" tamano={16} /></Link>
      </TarjetaSeccion>
    )
  }

  const etiqueta = `${titulo}: ${partes.map((p) => `${p.texto} ${p.cantidad}`).join(', ')}`
  const visibles = partes.filter((p) => p.cantidad > 0)
  const hueco = visibles.length > 1 ? HUECO : 0
  let inicio = 0
  const arcos = visibles.map((p) => {
    const largo = (p.cantidad / total) * CIRCUNFERENCIA
    const arco = { ...p, trazo: Math.max(largo - hueco, TRAZO_MINIMO), desde: inicio + hueco / 2 }
    inicio += largo
    return arco
  })

  return (
    <TarjetaSeccion className="anillo" titulo={titulo} descripcion={descripcion}>
      <div className="anillo-lienzo">
        <svg className="anillo-svg" viewBox={`0 0 ${TAMANO} ${TAMANO}`} role="img" aria-label={etiqueta}>
          <g transform={`rotate(-90 ${TAMANO / 2} ${TAMANO / 2})`}>
            {arcos.map((a) => (
              <circle
                key={a.clave}
                className={`anillo-arco anillo-arco-${a.clave}`}
                cx={TAMANO / 2}
                cy={TAMANO / 2}
                r={RADIO}
                strokeWidth={GROSOR}
                strokeDasharray={`${a.trazo} ${CIRCUNFERENCIA - a.trazo}`}
                strokeDashoffset={-a.desde}
              />
            ))}
          </g>
        </svg>
        <div className="anillo-centro">
          <strong>{NUMERO.format(entero(cifras.referenciasActivas))}</strong>
          <span>Referencias</span>
        </div>
      </div>
      <ul className="anillo-leyenda">
        {partes.map((p) => (
          <li key={p.clave}>
            <i className={`anillo-punto anillo-punto-${p.clave}`} aria-hidden="true" />
            <span>{p.texto}</span>
            <b>{p.porcentaje} %</b>
          </li>
        ))}
      </ul>
      <Link className="boton secundario anillo-enlace" to="/catalogo">Ver inventario completo <Icono nombre="arrow" tamano={16} /></Link>
    </TarjetaSeccion>
  )
}
