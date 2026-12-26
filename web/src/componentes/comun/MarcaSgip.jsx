import { Link } from 'react-router'
import '../../estilos/comun.css'

// En el menú el nombre es un rótulo más: con el menú plegado queda solo para el lector de pantalla.
const CLASE_DEL_NOMBRE = { menu: 'menu-rotulo' }

/**
 * La marca de SGIP: la «S» con toldo y el nombre, que juntos son el enlace de regreso a casa. Una sola pieza
 * para el menú, las pantallas de acceso y la landing. `marca-sgip--<variante>` fija el tamaño de la «S»
 * (comun.css); la letra del nombre la pone cada sitio en su hoja. La «S» es decorativa (alt vacío) y el nombre
 * accesible del enlace dice adónde lleva.
 *
 * `destino`: por defecto «/», que ya decide entre la landing y el inicio del rol (App.jsx). El menú lateral pasa
 * el inicio del rol, para no salir de la pantalla en la que ya se está. Si empieza por «#» es un ancla de la
 * misma página y va en un <a>.
 * `sobreOscuro`: sobre el panel oscuro (--chrome) el morado de la «S» contrasta poco, así que va el ícono de la
 * app, la «S» clara sobre su cuadrado morado (public/icono.svg).
 */
export default function MarcaSgip({ variante, sobreOscuro = false, destino = '/', titulo, alPulsar }) {
  const esAncla = destino.startsWith('#')
  const Enlace = esAncla ? 'a' : Link
  const clases = ['marca-sgip', `marca-sgip--${variante}`, sobreOscuro && 'marca-sgip--sobre-oscuro']
  const clasesDelNombre = ['marca-sgip__nombre', CLASE_DEL_NOMBRE[variante]]
  return (
    <Enlace
      {...(esAncla ? { href: destino } : { to: destino })}
      className={clases.filter(Boolean).join(' ')}
      aria-label="SGIP, ir a la página principal"
      title={titulo}
      onClick={alPulsar}
    >
      <img src={sobreOscuro ? '/icono.svg' : '/marca/sgip-s.svg'} alt="" className="marca-sgip__s" />
      <span className={clasesDelNombre.filter(Boolean).join(' ')}>SGIP</span>
    </Enlace>
  )
}
