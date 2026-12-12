import '../../estilos/comun.css'

/** Mensaje para un 403 del servidor: la persona no tiene permiso para ver esta información. */
export default function EstadoSinPermiso() {
  return (
    <div className="estado-comun">
      <p className="estado-titulo">No tienes permiso para ver esto</p>
      <p>Si lo necesitas, pídele acceso al administrador de tu empresa.</p>
    </div>
  )
}
