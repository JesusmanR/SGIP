import { Link } from 'react-router'

/** Cuándo un rechazo del servidor es «llegaste al límite de tu plan» (409 LIMITE_PLAN). */
export const esLimiteDePlan = (error) => error?.estado === 409 && error?.codigo === 'LIMITE_PLAN'

/** El enlace a «Mi plan» que acompaña a un aviso de límite. Solo lo ve quien puede crear: el administrador. */
export default function EnlaceVerPlanes() {
  return <> <Link to="/mi-plan">Ver planes</Link></>
}
