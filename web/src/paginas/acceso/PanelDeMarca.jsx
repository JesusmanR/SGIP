import '../../estilos/acceso.css'

/** El panel oscuro con la marca que acompaña al formulario de ingreso y al de registro; solo cabe en pantalla ancha. */
export default function PanelDeMarca() {
  return (
    <aside className="acceso-marca">
      <p className="acceso-logo">SGIP</p>
      <p className="acceso-rotulo">Inventario inteligente</p>
      <p className="acceso-lema">
        Control total.<br />Decisiones más <em>claras.</em>
      </p>
      <p className="acceso-descripcion">Sistema de gestión de inventario y precios.</p>
    </aside>
  )
}
