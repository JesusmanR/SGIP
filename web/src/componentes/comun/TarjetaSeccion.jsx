import { useId } from 'react'
import '../../estilos/comun.css'

/**
 * Tarjeta de sección, numerada si hace falta («01 Cliente», «02 Productos»): encabezado con su
 * número, su título, una línea que explica qué se hace ahí y, a la derecha, las acciones.
 * El número es solo decoración (aria-hidden); la región se nombra por su título.
 */
export default function TarjetaSeccion({ numero, titulo, descripcion, acciones, children }) {
  const id = useId()
  return (
    <section className="tarjeta-seccion" aria-labelledby={id}>
      <header className="tarjeta-seccion-cabeza">
        {numero && <span className="tarjeta-seccion-numero" aria-hidden="true">{numero}</span>}
        <div className="tarjeta-seccion-texto">
          <h2 id={id} className="tarjeta-seccion-titulo">{titulo}</h2>
          {descripcion && <p className="tarjeta-seccion-descripcion">{descripcion}</p>}
        </div>
        {acciones && <div className="tarjeta-seccion-acciones">{acciones}</div>}
      </header>
      {children}
    </section>
  )
}
