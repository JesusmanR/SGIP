import { useMiPlan } from '../hooks/useMiPlan.js'
import { NUMERO } from '../servicios/formato.js'
import '../estilos/comun.css'

/**
 * La línea de uso frente al límite del plan: «3 de 5 usuarios de tu plan», «48 de 1.000 productos de tu plan».
 * Sin datos del plan, o con un tope sin límite (productos en Pro), no pinta nada.
 */
export default function UsoDelPlan({ que }) {
  const miPlan = useMiPlan()
  const limite = miPlan?.limites?.[que]
  const usado = miPlan?.uso?.[que]
  if (limite == null || usado == null) return null
  return <p className="uso-plan">{NUMERO.format(usado)} de {NUMERO.format(limite)} {que} de tu plan</p>
}
