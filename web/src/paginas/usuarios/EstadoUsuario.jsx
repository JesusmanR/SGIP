import InsigniaEstado from '../../componentes/comun/InsigniaEstado.jsx'
import '../../estilos/usuarios.css'

/**
 * El estado de una cuenta, siempre en texto: los colores de estado se
 * confunden en escala de grises (ADR-0009).
 *
 * Una cuenta puede estar a la vez activa y bloqueada, o inactiva y con el
 * cambio de contraseña pendiente, así que cada condición lleva su propia
 * etiqueta en lugar de elegir una sola.
 */
export default function EstadoUsuario({ usuario }) {
  return (
    <span className="estados-usuario">
      <InsigniaEstado tono={usuario.activo ? 'exito' : 'apagado'}>
        {usuario.activo ? 'Activo' : 'Inactivo'}
      </InsigniaEstado>
      {usuario.bloqueado && <InsigniaEstado tono="peligro">Bloqueado</InsigniaEstado>}
      {usuario.cambioClaveRequerido && (
        <InsigniaEstado tono="aviso">Debe cambiar la contraseña</InsigniaEstado>
      )}
    </span>
  )
}
