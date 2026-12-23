import '../../estilos/comun.css'

// En el acceso es un párrafo, como el rótulo «SGIP» que reemplaza; en el menú y la landing va en línea.
// En el menú el nombre es un rótulo más: con el menú plegado queda solo para el lector de pantalla.
const VARIANTES = {
  menu: { Etiqueta: 'span', clase: 'marca-sgip--menu', claseNombre: 'menu-rotulo' },
  acceso: { Etiqueta: 'p', clase: 'marca-sgip--acceso' },
  landing: { Etiqueta: 'span', clase: 'marca-sgip--landing' },
}

/**
 * La marca de SGIP: la «S» con toldo y el nombre. Una sola pieza para el menú, las pantallas de acceso y la
 * landing. `marca-sgip--<variante>` fija el tamaño de la «S» (comun.css); la letra del nombre la pone cada sitio
 * en su hoja. La «S» es decorativa (alt vacío): el nombre ya la lee.
 *
 * `sobreOscuro`: sobre el panel oscuro (--chrome) el morado de la «S» contrasta poco, así que va el ícono de la
 * app, la «S» clara sobre su cuadrado morado (public/icono.svg).
 */
export default function MarcaSgip({ variante, sobreOscuro = false }) {
  const { Etiqueta, clase, claseNombre } = VARIANTES[variante]
  return (
    <Etiqueta className={`marca-sgip ${clase}`}>
      <img src={sobreOscuro ? '/icono.svg' : '/marca/sgip-s.svg'} alt="" className="marca-sgip__s" />
      <span className={claseNombre}>SGIP</span>
    </Etiqueta>
  )
}
