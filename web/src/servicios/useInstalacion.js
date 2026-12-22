import { useSyncExternalStore } from 'react'
import { instalar, puedeInstalar, suscribirInstalacion } from './instalacion.js'

const leer = () => puedeInstalar()

/** Si este navegador ofrece instalar SGIP ahora, y la acción que abre su diálogo. */
export function useInstalacion() {
  const puede = useSyncExternalStore(suscribirInstalacion, leer, () => false)
  return { puede, instalar }
}
