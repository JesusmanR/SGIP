import '../../estilos/comun.css'
import IconoEstado from './IconoEstado.jsx'

/** Estado «sin resultados»: explica por qué no hay nada y, opcionalmente, ofrece una acción para empezar. */
export default function EstadoVacio({ titulo, detalle, accion }) {
  return (
    <div className="estado-comun">
      <IconoEstado tipo="vacio" />
      <p className="estado-titulo">{titulo}</p>
      {detalle && <p>{detalle}</p>}
      {accion}
    </div>
  )
}
