import { useEffect, useState } from 'react'
import { useLocation, useNavigate } from 'react-router'
import EncabezadoPagina from '../../componentes/comun/EncabezadoPagina.jsx'
import EstadoCarga from '../../componentes/comun/EstadoCarga.jsx'
import EstadoError from '../../componentes/comun/EstadoError.jsx'
import EstadoSinPermiso from '../../componentes/comun/EstadoSinPermiso.jsx'
import { useDatos } from '../../hooks/useDatos.js'
import { apiImpuestos } from '../../servicios/api/impuestos.js'
import '../../estilos/impuestos.css'
import CatalogoImpuestos from './CatalogoImpuestos.jsx'
import Configuracion from './Configuracion.jsx'
import ReglasIva from './ReglasIva.jsx'

/** La regla que alcanza a todos los productos con IVA y rige hoy: la que el INC deja de aplicar. */
const esReglaGeneralDeIva = (r) => r.vigente && r.especificidad === 0 && (r.clase ?? 'IVA') === 'IVA'

/** Lo de debajo de la configuración guardada; las reglas se cargan aquí para compartirlas entre dos tarjetas. */
function Contenido({ datos, aviso, recargar }) {
  const reglas = useDatos(() => apiImpuestos.reglas(), [])
  return (
    <div className="pila">
      <Configuracion
        guardada={datos} alGuardar={recargar}
        hayReglaGeneral={datos.responsableIva && Boolean(reglas.datos?.some(esReglaGeneralDeIva))}
      />
      <ReglasIva reglas={reglas} responsable={datos.responsableIva} responsableInc={datos.responsableInc === true} avisoInicial={aviso} />
      <CatalogoImpuestos />
    </div>
  )
}

/**
 * Pantalla P-46 · impuestos de la empresa. Lo primero es la configuración;
 * lo demás (reglas y catálogo) cuelga de ella y carga cada cosa por su lado,
 * de modo que si una falla, el resto sigue a la vista.
 */
export default function Pantalla() {
  const ubicacion = useLocation()
  const navegar = useNavigate()
  // El aviso viaja en el estado de la navegación; se guarda aquí y se borra de
  // la historia para que no reaparezca al recargar la página.
  const [aviso] = useState(ubicacion.state?.aviso)
  useEffect(() => {
    if (aviso) navegar(ubicacion.pathname, { replace: true, state: null })
  }, [])
  const { datos, error, sinPermiso, recargar } = useDatos(() => apiImpuestos.configuracion(), [])

  let cuerpo
  if (sinPermiso) cuerpo = <EstadoSinPermiso />
  else if (error) cuerpo = <EstadoError error={error} alReintentar={recargar} />
  else if (!datos) cuerpo = <EstadoCarga mensaje="Cargando impuestos…" />
  else {
    cuerpo = <Contenido datos={datos} aviso={aviso} recargar={recargar} />
  }

  return (
    <div className="contenido seccion-impuestos">
      <EncabezadoPagina
        titulo="Impuestos"
        subtitulo="Si tu negocio cobra IVA o no, y qué impuesto lleva cada producto."
      />
      {cuerpo}
    </div>
  )
}
