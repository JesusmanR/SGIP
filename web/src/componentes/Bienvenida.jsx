import { useEffect, useId, useRef, useState } from 'react'
import { Link, useLocation, useNavigate } from 'react-router'
import '../estilos/panel.css'

/**
 * El aviso de bienvenida de quien acaba de crear su cuenta en /registro, con los dos primeros pasos.
 *
 * Llega en el estado de la navegación (`{ bienvenida: true }`), que se lee una vez y se limpia: no vuelve a salir
 * al recargar. Tiene que montarse una sola vez por visita al panel, fuera de sus estados de carga: si se montara
 * con los datos, el estado ya estaría limpio.
 */
export default function Bienvenida() {
  const navegar = useNavigate()
  const { pathname, state } = useLocation()
  const [visible, setVisible] = useState(() => state?.bienvenida === true)
  const region = useRef(null)
  const id = useId()

  useEffect(() => {
    if (!visible) return
    // Viene de una pantalla que ya no existe: sin esto el foco queda en la página y el lector no dice nada.
    region.current?.focus()
    navegar(pathname, { replace: true, state: null })
    // Una sola vez, al llegar: después, el estado ya está limpio.
  }, [])

  function cerrar() {
    // El foco se mueve antes de quitar el botón; si no, caería al <body>.
    const titulo = document.querySelector('main h1')
    titulo?.setAttribute('tabindex', '-1')
    titulo?.focus()
    setVisible(false)
  }

  if (!visible) return null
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
