import { Link } from 'react-router'
import Aviso from './comun/Aviso.jsx'
import { useMiPlan } from '../hooks/useMiPlan.js'
import { incluye, nombreDePlan } from '../servicios/plan.js'
import { esAdministrador } from '../servicios/sesion.js'

/**
 * Aviso de arriba de una página cuyo plan no permite crear lo nuevo (lo ya creado se sigue
 * terminando). `texto` es lo que no se puede crear: «domicilios», «encargos»; `nuevos` concuerda con el género. Sin función no
 * pinta nada. Solo el administrador ve «Ver planes»: es el único que puede ir a «Mi plan».
 */
export default function AvisoPlan({ funcion, texto, nuevos = 'nuevos' }) {
  const miPlan = useMiPlan()
  if (incluye(miPlan, funcion)) return null
  return (
    <Aviso tipo="aviso">
      Tu plan {nombreDePlan(miPlan.efectivo)} no incluye crear {nuevos} {texto}. Puedes terminar {nuevos === 'nuevas' ? 'las' : 'los'} que ya tienes.
      {esAdministrador() && <> <Link to="/mi-plan">Ver planes</Link></>}
    </Aviso>
  )
}
