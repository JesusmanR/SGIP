import { useRef, useState } from 'react'
import { Link, useLocation } from 'react-router'
import Avatar from '../../componentes/comun/Avatar.jsx'
import Aviso from '../../componentes/comun/Aviso.jsx'
import Confirmacion from '../../componentes/comun/Confirmacion.jsx'
import EncabezadoPagina from '../../componentes/comun/EncabezadoPagina.jsx'
import TarjetaSeccion from '../../componentes/comun/TarjetaSeccion.jsx'
import EnlaceVerPlanes, { esLimiteDePlan } from '../../componentes/EnlaceVerPlanes.jsx'
import { apiUsuarios } from '../../servicios/api/usuarios.js'
import { invalidarEmpresaActual } from '../../servicios/empresaActual.js'
import { fechaCorta } from '../../servicios/formato.js'
import ConUsuario from './ConUsuario.jsx'
import EstadoUsuario from './EstadoUsuario.jsx'
import { etiquetaDeRol } from './roles.js'
import '../../estilos/usuarios.css'

/** Lo que cada acción con confirmación le dice a quien la va a hacer. */
// Textos y llamada de cada acción que pide confirmación (desactivar y desbloquear); activar no la necesita.
const CONFIRMACIONES = {
  desactivar: (u) => ({
    pregunta: `¿Desactivar la cuenta de ${u.nombre}?`,
    detalle: 'No podrá entrar al sistema mientras esté desactivada. No se borra nada: '
      + 'todo lo que registró se conserva y puedes volver a activar la cuenta cuando quieras.',
    boton: 'Sí, desactivar',
    llamar: (id) => apiUsuarios.desactivar(id),
    exito: 'Cuenta desactivada.',
  }),
  desbloquear: (u) => ({
    pregunta: `¿Desbloquear la cuenta de ${u.nombre}?`,
    detalle: 'Podrá volver a intentar entrar. Desbloquear no cambia su contraseña.',
    boton: 'Sí, desbloquear',
    llamar: (id) => apiUsuarios.desbloquear(id),
    exito: 'Cuenta desbloqueada.',
  }),
}

/** Ficha de un usuario con sus acciones: editar, activar, desactivar y desbloquear. */
function Ficha({ usuario, recargar, avisoInicial }) {
  const [confirmando, setConfirmando] = useState(null)
  const [enviando, setEnviando] = useState(false)
  const [exito, setExito] = useState(avisoInicial ?? null)
  const [error, setError] = useState(null)
  const [limite, setLimite] = useState(false)
  const pagina = useRef(null)
  const enCurso = useRef(false)

  /** Ejecuta una acción sobre la cuenta: evita doble envío, la llama, recarga la ficha y anuncia el resultado (o el error). */
  async function ejecutar(llamar, mensajeExito) {
    if (enCurso.current) return
    enCurso.current = true
    setEnviando(true)
    setError(null)
    setExito(null)
    try {
      await llamar(usuario.usuarioId)
      // Activar y desactivar cambian el uso del plan; desbloquear no, pero volver a pedir es barato.
      invalidarEmpresaActual()
      setConfirmando(null)
      setExito(mensajeExito)
      recargar()
    } catch (e) {
      setConfirmando(null)
      setLimite(esLimiteDePlan(e))
      setError(e.message || 'No se pudo completar la operación.')
    } finally {
      enCurso.current = false
      setEnviando(false)
    }
  }

  const pedida = confirmando ? CONFIRMACIONES[confirmando](usuario) : null

  const acciones = pedida ? null : (
    <>
      {usuario.bloqueado && (
        <button type="button" className="boton" onClick={() => setConfirmando('desbloquear')}>Desbloquear</button>
      )}
      {usuario.activo ? (
        <button type="button" className="boton secundario" onClick={() => setConfirmando('desactivar')}>Desactivar</button>
      ) : (
        <button
          type="button" className="boton" disabled={enviando}
          onClick={() => ejecutar((id) => apiUsuarios.activar(id), 'Cuenta activada.')}
        >
          Activar
        </button>
      )}
    </>
  )

  return (
    <div className="contenido usuarios-pagina" tabIndex={-1} ref={pagina}>
      <p className="volver"><Link to="/usuarios">Volver a usuarios</Link></p>
      <EncabezadoPagina
        titulo={usuario.nombre}
        acciones={<Link to={`/usuarios/${usuario.usuarioId}/editar`} className="boton secundario enlace-boton">Editar</Link>}
      />

      {exito && <Aviso tipo="exito">{exito}</Aviso>}
      {error && <Aviso tipo="peligro">{error}{limite && <EnlaceVerPlanes />}</Aviso>}

      <TarjetaSeccion titulo="Datos del usuario" acciones={acciones}>
        <div className="ficha">
          <Avatar nombre={usuario.nombre} />
          <div className="ficha-cuerpo">
            <dl className="ficha-datos">
              <div><dt>Correo</dt><dd>{usuario.correo}</dd></div>
              <div><dt>Rol</dt><dd>{etiquetaDeRol(usuario.rol)}</dd></div>
              <div><dt>Estado</dt><dd><EstadoUsuario usuario={usuario} /></dd></div>
              <div><dt>Creado</dt><dd>{fechaCorta(usuario.creadoEn)}</dd></div>
            </dl>
            {usuario.bloqueado && (
              <p className="nota">
                La cuenta se bloqueó por demasiados intentos fallidos de entrada.
                Desbloquear no cambia la contraseña.
              </p>
            )}
            {usuario.cambioClaveRequerido && (
              <p className="nota">
                Entra con la contraseña inicial que le diste y el sistema le pedirá cambiarla.
              </p>
            )}
          </div>
        </div>
      </TarjetaSeccion>

      {pedida ? (
        <Confirmacion
          pregunta={pedida.pregunta}
          detalle={pedida.detalle}
          textoConfirmar={pedida.boton}
          enviando={enviando}
          focoEstable={pagina}
          alConfirmar={() => ejecutar(pedida.llamar, pedida.exito)}
          alCancelar={() => setConfirmando(null)}
        />
      ) : null}
    </div>
  )
}

/** Pantalla P-20 · ficha de un usuario con sus acciones. */
export default function DetalleUsuario({ usuarioId }) {
  const aviso = useLocation().state?.aviso
  return (
    <ConUsuario
      usuarioId={usuarioId}
      hijos={(usuario, recargar) => <Ficha usuario={usuario} recargar={recargar} avisoInicial={aviso} />}
    />
  )
}
