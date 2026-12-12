import { Link } from 'react-router'
import { apiInventario } from '../servicios/api/inventario.js'
import { haceCuanto } from '../servicios/formato.js'
import { conSigno, tipoDe, variacion } from '../paginas/inventario/movimientos.js'
import { useDatos } from '../hooks/useDatos.js'
import Icono from './comun/Icono.jsx'
import TarjetaSeccion from './comun/TarjetaSeccion.jsx'
import '../estilos/graficas.css'

const CUANTOS = 8

// Ficha por tipo de movimiento. Un tipo desconocido cae en la morada con un ícono neutro.
const FICHAS = {
  INGRESO: { icono: 'box', tono: 'verde' },
  EGRESO: { icono: 'cart', tono: 'naranja' },
  DEVOLUCION: { icono: 'return', tono: 'azul' },
  AJUSTE: { icono: 'swap', tono: 'morado' },
}
const FICHA_DESCONOCIDA = { icono: 'swap', tono: 'morado' }

/** Últimos movimientos de inventario. Pide sus propios datos y maneja su propio error. */
export default function ActividadReciente({ cargar = () => apiInventario.movimientos(CUANTOS) }) {
  const { datos, cargando, error, recargar } = useDatos(cargar)
  const titulo = 'Actividad reciente'
  const descripcion = 'Últimos movimientos registrados'
  const verTodos = (
    <Link className="actividad-ver" to="/inventario" aria-label="Ver todos los movimientos">Ver todos <Icono nombre="arrow" tamano={15} /></Link>
  )

  if (cargando && !datos) {
    return (
      <TarjetaSeccion className="actividad" titulo={titulo} descripcion={descripcion} aria-busy="true">
        <div className="actividad-esqueleto" aria-hidden="true" />
        <p className="oculto-visualmente" role="status">Cargando actividad…</p>
      </TarjetaSeccion>
    )
  }

  if (error || !datos) {
    return (
      <TarjetaSeccion className="actividad" titulo={titulo} descripcion={descripcion}>
        <p className="grafica-error" role="alert">No se pudo cargar la actividad reciente.</p>
        <button type="button" className="boton secundario" onClick={recargar}>Reintentar</button>
      </TarjetaSeccion>
    )
  }

  if (datos.length === 0) {
    return (
      <TarjetaSeccion className="actividad" titulo={titulo} descripcion={descripcion} acciones={verTodos}>
        <p className="grafica-vacio">Todavía no hay movimientos</p>
      </TarjetaSeccion>
    )
  }

  const ahora = new Date()
  return (
    <TarjetaSeccion className="actividad" titulo={titulo} descripcion={descripcion} acciones={verTodos}>
      <ul className="actividad-lista">
        {datos.slice(0, CUANTOS).map((m) => {
          const ficha = FICHAS[m.tipo] ?? FICHA_DESCONOCIDA
          const v = variacion(m)
          return (
            <li key={m.movimientoId} className="actividad-fila">
              <span className={`actividad-icono actividad-icono--${ficha.tono}`} aria-hidden="true">
                <Icono nombre={ficha.icono} tamano={18} />
              </span>
              <span className="actividad-texto">
                <strong>{tipoDe(m.tipo).texto}</strong>
                <small className="actividad-producto" title={m.producto}>{m.producto}</small>
                <small className="actividad-cantidad">{`${conSigno(v)} ${Math.abs(v) === 1 ? 'unidad' : 'unidades'}`}</small>
              </span>
              <time className="actividad-hora" dateTime={m.fecha}>{haceCuanto(m.fecha, ahora)}</time>
            </li>
          )
        })}
      </ul>
    </TarjetaSeccion>
  )
}
