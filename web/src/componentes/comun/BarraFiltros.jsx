import '../../estilos/comun.css'

/**
 * Contenedor de los filtros de una lista: tarjeta con los controles en fila que se parte sola.
 * No impone `<form>` (`as="form"` si la pantalla lo necesita). `busqueda` la marca como región de
 * búsqueda; `alLimpiar` agrega el botón «Limpiar» al final.
 */
export default function BarraFiltros({
  as: Etiqueta = 'div', busqueda = false, alLimpiar, textoLimpiar = 'Limpiar', className, children, ...resto
}) {
  return (
    <Etiqueta className={['barra-filtros', busqueda && 'barra-filtros--busqueda', className].filter(Boolean).join(' ')} role={busqueda ? 'search' : undefined} {...resto}>
      {children}
      {alLimpiar && <button type="button" className="enlace barra-filtros-limpiar" onClick={alLimpiar}>{textoLimpiar}</button>}
    </Etiqueta>
  )
}
