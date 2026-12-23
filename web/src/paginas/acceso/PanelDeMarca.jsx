import MarcaSgip from '../../componentes/comun/MarcaSgip.jsx'
import '../../estilos/acceso.css'

/** El panel oscuro con la marca que acompaña al formulario de ingreso y al de registro; solo cabe en pantalla ancha. */
export default function PanelDeMarca() {
  return (
    <aside className="acceso-marca">
      <MarcaSgip variante="acceso" sobreOscuro />
      <p className="acceso-rotulo">Inventario inteligente</p>
      <p className="acceso-lema">
        Control total.<br />Decisiones más <em>claras.</em>
      </p>
      <p className="acceso-descripcion">Sistema de gestión de inventario y precios.</p>
    </aside>
  )
}
