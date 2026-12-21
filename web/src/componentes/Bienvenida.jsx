import { useEffect, useId, useRef, useState } from 'react'
import { Link, useLocation, useNavigate } from 'react-router'
import '../estilos/panel.css'

/**
 * Si hay que dar la bienvenida, y cómo dejar de darla: `[visible, ocultar]`.
 *
 * Llega en el estado de la navegación (`{ bienvenida: true }`), que se lee una vez y se limpia: no vuelve a salir
 * al recargar. Se usa en un componente que no se desmonte con los estados de carga del panel: si se leyera al llegar
 * los datos, el estado ya estaría limpio.
 */
export function useBienvenida() {
  const navegar = useNavigate()
  const { pathname, state } = useLocation()
  const [visible, setVisible] = useState(() => state?.bienvenida === true)
  useEffect(() => {
    // Una sola vez, al llegar: después, el estado ya está limpio.
    if (visible) navegar(pathname, { replace: true, state: null })
  }, [])

  return [visible, () => setVisible(false)]
}

/** El aviso de quien acaba de crear su cuenta en /registro, con los dos primeros pasos. */
export default function Bienvenida({ alCerrar }) {
  const region = useRef(null)
  const id = useId()

  // Viene de una pantalla que ya no existe: sin esto el foco queda en la página y el lector no dice nada.
  useEffect(() => { region.current?.focus() }, [])

  function cerrar() {
    // El foco se mueve antes de quitar el botón; si no, caería al <body>. Mientras el panel carga, su título es el del
    // esqueleto y se cambia por otro al llegar los datos: ahí el foco va al contenido, que no se desmonta.
    const cargando = document.querySelector('.panel-pagina[aria-busy="true"]')
    const destino = document.querySelector(cargando ? '#contenido-principal' : 'main h1')
    destino?.setAttribute('tabindex', '-1')
    destino?.focus()
    alCerrar()
  }

  return (
    <div className="panel-bienvenida">
      <section className="aviso exito" ref={region} tabIndex={-1} aria-labelledby={id}>
        <p id={id}>Tu cuenta quedó lista. Tienes todo SGIP gratis por 30 días.</p>
        <div className="panel-bienvenida-acciones">
          <Link to="/catalogo">Agrega tus productos</Link>
          <Link to="/usuarios">Crea a tus vendedores</Link>
          <button type="button" className="boton secundario" onClick={cerrar}>Cerrar aviso</button>
        </div>
      </section>
    </div>
  )
}
