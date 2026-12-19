import { useEffect, useId, useLayoutEffect, useRef, useState } from 'react'
import { PESOS } from '../../servicios/formato.js'
import '../../estilos/caja.css'
import { cantidadDe, nombreDe, precioDe } from './venta.js'

// Cuánto dura el resalte de la línea que acaba de entrar (o de subir su cantidad).
const RESALTE_MS = 1600

/**
 * La clave de la última línea que entró o subió de cantidad entre dos estados del carrito, o null
 * (al quitar o al bajar no se resalta nada).
 */
function lineaQueCrecio(antes, lineas) {
  let ultima = null
  for (const l of lineas) {
    const n = cantidadDe(l)
    if (!antes.has(l.clave) || (!Number.isNaN(n) && n > (antes.get(l.clave) ?? 0))) ultima = l.clave
  }
  return ultima
}

/** Las cantidades del carrito por clave; una cantidad a medio escribir cuenta como 0. */
const cantidades = (lineas) => new Map(lineas.map((l) => [l.clave, Number.isNaN(cantidadDe(l)) ? 0 : cantidadDe(l)]))

/**
 * «Lo que lleva»: el carrito en corto, dentro del resumen, como la tirilla de una caja registradora.
 * La tabla de «01 Productos» queda bajo la cuadrícula y en un portátil no se ve; aquí el cajero ve cada
 * producto en cuanto entra y lo quita si el cliente cambia de opinión.
 *
 * Va en el orden de `lineas` (el de llegada), no en el de `vista.lineas` (que ordena por producto).
 * `alQuitar` es el mismo de la tabla; `deshabilitado` es el mismo «congelado» que apaga la tabla.
 */
export default function TicketVenta({ lineas, vista, alQuitar, deshabilitado }) {
  const idTitulo = useId()
  const lista = useRef(null)
  const filas = useRef(new Map())
  const previas = useRef(null)
  // `vez` cambia en cada resalte: vuelve a montar el destello aunque sea la misma línea otra vez.
  const [reciente, setReciente] = useState(null) // { clave, vez } | null

  useEffect(() => {
    const antes = previas.current
    previas.current = cantidades(lineas)
    if (!antes) return // al montar no se resalta nada
    const clave = lineaQueCrecio(antes, lineas)
    if (clave) setReciente((r) => ({ clave, vez: (r?.vez ?? 0) + 1 }))
  }, [lineas])

  // El resalte se apaga solo; uno nuevo reinicia la cuenta.
  useEffect(() => {
    if (!reciente) return undefined
    const reloj = setTimeout(() => setReciente(null), RESALTE_MS)
    return () => clearTimeout(reloj)
  }, [reciente])

  // La línea resaltada se trae a la vista dentro del ticket, nunca moviendo la página: en el celular el
  // resumen queda bajo los productos y el cajero sigue escaneando arriba. El foco no se toca.
  useEffect(() => {
    const caja = lista.current
    const fila = reciente && filas.current.get(reciente.clave)
    if (!caja || !fila || caja.scrollHeight <= caja.clientHeight) return
    const arriba = fila.offsetTop
    const abajo = arriba + fila.offsetHeight
    if (arriba < caja.scrollTop) caja.scrollTop = arriba
    else if (abajo > caja.scrollTop + caja.clientHeight) caja.scrollTop = abajo - caja.clientHeight
  }, [reciente])

  // Si la lista desborda su caja, se puede desplazar con el teclado: recibe el foco (también con la venta
  // quieta, cuando los «Quitar» están apagados). Si cabe, no suma una parada de tabulador.
  const [desborda, setDesborda] = useState(false)
  useLayoutEffect(() => {
    const medir = () => {
      const caja = lista.current
      setDesborda(Boolean(caja) && caja.scrollHeight > caja.clientHeight)
    }
    medir()
    window.addEventListener('resize', medir)
    return () => window.removeEventListener('resize', medir)
  }, [lineas])

  const calculos = new Map(vista.lineas.map((x) => [x.clave, x]))

  return (
    <section className="caja-ticket" aria-labelledby={idTitulo}>
      {/* El nombre de la región y de la lista es fijo; la cuenta se ve, pero queda fuera del nombre. */}
      <h3 className="caja-ticket-titulo">
        <span id={idTitulo}>Lo que lleva</span> <span className="caja-ticket-cuenta">({lineas.length})</span>
      </h3>
      {lineas.length === 0 ? (
        <p className="caja-ticket-vacio">Aún no hay productos.</p>
      ) : (
        <>
          <p className="caja-ticket-nota">Precios sin impuestos; totales con impuestos.</p>
          {/* Mismo «congelado» que la tabla: un fieldset deshabilitado apaga todos los «Quitar». */}
          <fieldset className="caja-congelable" disabled={deshabilitado}>
            <ul ref={lista} className="caja-ticket-lista" aria-labelledby={idTitulo} tabIndex={desborda ? 0 : undefined}>
              {lineas.map((l) => {
                const nombre = nombreDe(l)
                const cantidad = cantidadDe(l)
                const calculo = calculos.get(l.clave)
                const esReciente = reciente?.clave === l.clave
                return (
                  <li
                    key={l.clave} className={esReciente ? 'caja-ticket-fila caja-ticket-reciente' : 'caja-ticket-fila'}
                    ref={(nodo) => { if (nodo) filas.current.set(l.clave, nodo); else filas.current.delete(l.clave) }}
                  >
                    {esReciente && <span key={reciente.vez} className="caja-ticket-destello" aria-hidden="true" />}
                    <span className="caja-ticket-nombre">{nombre}</span>
                    <span className="caja-ticket-detalle cifra">
                      {Number.isNaN(cantidad) ? 'Falta la cantidad' : `${cantidad} × ${PESOS.format(precioDe(l))}`}
                    </span>
                    <span className="caja-ticket-total cifra">
                      {calculo && !Number.isNaN(cantidad) ? PESOS.format(calculo.total) : '—'}
                    </span>
                    <button
                      type="button" className="boton secundario menudo caja-ticket-quitar" aria-label={`Quitar ${nombre}`}
                      onClick={() => alQuitar(l.clave)}
                    >
                      Quitar
                    </button>
                  </li>
                )
              })}
            </ul>
          </fieldset>
        </>
      )}
    </section>
  )
}
