import { Link } from 'react-router'
import Icono from './comun/Icono.jsx'
import { nombreDePlan, planMinimo } from '../servicios/plan.js'
import '../estilos/comun.css'

// Una línea de qué hace cada función, para quien aún no la tiene.
const QUE_HACE = {
  IMPORTAR_PRECIOS: 'Actualiza los costos de muchos productos a la vez con la lista de tu proveedor.',
  INFORMES: 'Descarga tus ventas, inventario y más en Excel.',
  CATALOGO_QR: 'Publica tu catálogo con un código QR que tus clientes escanean para ver tus productos y precios.',
}

/**
 * Pantalla de una función que el plan de la empresa no incluye. Solo el administrador
 * puede ir a «Mi plan»; los demás roles ven la pista para pedirle el cambio.
 */
export default function PlanNoIncluido({ funcion, rol }) {
  const plan = nombreDePlan(planMinimo(funcion))
  return (
    <div className="contenido">
      <div className="estado-comun">
        <Icono nombre="lock" tamano={28} />
        <h1 className="estado-titulo">Disponible en el plan {plan}</h1>
        {QUE_HACE[funcion] && <p>{QUE_HACE[funcion]}</p>}
        {rol === 'ADMINISTRADOR'
          ? <Link to="/mi-plan" className="boton">Ver planes</Link>
          : <p>Pídele a tu administrador que mejore el plan.</p>}
      </div>
    </div>
  )
}
