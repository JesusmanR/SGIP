import { useRef, useState } from 'react'
import Aviso from '../../componentes/comun/Aviso.jsx'
import Campo from '../../componentes/comun/Campo.jsx'
import TarjetaSeccion from '../../componentes/comun/TarjetaSeccion.jsx'
import { apiPlataformaEmpresas } from '../../servicios/api/plataforma-empresas.js'
import { nombreDePlan } from '../../servicios/plan.js'
import '../../estilos/plataforma-empresas.css'

const PLANES = ['EMPRENDE', 'CRECE', 'PRO']

/**
 * El plan de la empresa. Solo la plataforma lo cambia: la empresa únicamente lo solicita desde «Mi plan».
 * Cambiarlo atiende su solicitud (la limpia) y queda en la bitácora con el motivo, que es opcional. En prueba es
 * distinto: poner justo el plan que la empresa pidió conserva la solicitud, para que «Mi plan» no vuelva a decirle
 * que elija; la limpia la activación.
 * No hay cobros aquí: este sistema no cobra ni factura.
 */
export default function PlanEmpresa({ empresa, alExito }) {
  const [plan, setPlan] = useState(empresa.planSolicitado ?? empresa.plan)
  const [motivo, setMotivo] = useState('')
  const [intentado, setIntentado] = useState(false)
  const [enviando, setEnviando] = useState(false)
  const [error, setError] = useState(null)
  const selector = useRef(null)
  const aviso = useRef(null)
  const enCurso = useRef(false)

  const igual = plan === empresa.plan
  const falla = igual ? 'Elige un plan distinto al actual.' : null

  /** Descarta la solicitud pendiente: mandar el plan actual la limpia en el servidor, sin cambiar nada ni anotar bitácora. */
  async function descartar() {
    if (enCurso.current) return
    setError(null)
    enCurso.current = true
    setEnviando(true)
    try {
      await apiPlataformaEmpresas.cambiarPlan(String(empresa.empresaId), empresa.plan, '')
      alExito('Solicitud descartada.')
    } catch (err) {
      setError(err.message || 'No se pudo descartar la solicitud.')
      setTimeout(() => aviso.current?.focus(), 0)
    } finally {
      enCurso.current = false
      setEnviando(false)
    }
  }

  /** Cambia el plan: valida que sea otro, lo manda con el motivo y avisa del éxito; un rechazo va en una alerta con el foco. */
  async function enviar(e) {
    e.preventDefault()
    if (enCurso.current) return
    setIntentado(true)
    setError(null)
    if (falla) {
      setTimeout(() => selector.current?.focus(), 0)
      return
    }
    enCurso.current = true
    setEnviando(true)
    try {
      await apiPlataformaEmpresas.cambiarPlan(String(empresa.empresaId), plan, motivo.trim())
      setMotivo('')
      setIntentado(false)
      alExito(`Plan cambiado a ${nombreDePlan(plan)}.`)
    } catch (err) {
      setError(err.message || 'No se pudo cambiar el plan.')
      setTimeout(() => aviso.current?.focus(), 0)
    } finally {
      enCurso.current = false
      setEnviando(false)
    }
  }

  return (
    <div className="empresas-identidad">
      <TarjetaSeccion
        titulo="Plan"
        descripcion="Es el plan que la empresa tiene al terminar su prueba gratuita; mientras dura la prueba usa todo el plan Pro. Queda registrado con tu motivo."
      >
        {error && (
          <div tabIndex={-1} ref={aviso} className="aviso-foco">
            <Aviso tipo="peligro">{error}</Aviso>
          </div>
        )}
        <form onSubmit={enviar} noValidate>
          <Campo etiqueta="Plan nuevo" motivo={intentado ? falla : null}>
            <select ref={selector} value={plan} onChange={(e) => setPlan(e.target.value)}>
              {PLANES.map((p) => <option key={p} value={p}>{nombreDePlan(p)}</option>)}
            </select>
          </Campo>
          <Campo etiqueta="Motivo del cambio (opcional)" ayuda="Hasta 200 caracteres. Queda en la bitácora de la plataforma.">
            <input type="text" autoComplete="off" maxLength={200} value={motivo} onChange={(e) => setMotivo(e.target.value)} />
          </Campo>
          <div className="empresas-acciones">
            <button type="submit" className="boton" disabled={enviando}>
              {enviando ? 'Guardando…' : 'Cambiar plan'}
            </button>
            {empresa.planSolicitado && (
              <button type="button" className="boton secundario" disabled={enviando} onClick={descartar}>
                Descartar solicitud
              </button>
            )}
          </div>
        </form>
      </TarjetaSeccion>
    </div>
  )
}
