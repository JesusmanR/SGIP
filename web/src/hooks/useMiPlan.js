import { leerSesion } from '../servicios/sesion.js'
import { useEmpresaActual } from './useEmpresaActual.js'

/** El plan de la empresa de la sesión (`miPlan` de GET /empresa), o null si aún no se conoce. */
export function useMiPlan() {
  const { empresa } = useEmpresaActual(leerSesion()?.rol ?? null)
  return empresa?.miPlan ?? null
}
