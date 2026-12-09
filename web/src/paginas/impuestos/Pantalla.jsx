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

/**
 * Pantalla P-46 · impuestos de la empresa. Lo primero es la configuración;
 * lo demás (reglas y catálogo) cuelga de ella y carga cada cosa por su lado,
 * de modo que si una falla, el resto sigue a la vista.
 */
/** Pantalla principal de Impuestos: configuración, catálogo y reglas de IVA; recibe avisos de las pantallas hijas por el estado de la navegación. */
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
    cuerpo = (
      <div className="pila">
        <Configuracion guardada={datos} alGuardar={recargar} />
        <ReglasIva responsable={datos.responsableIva} avisoInicial={aviso} />
        <CatalogoImpuestos />
      </div>
    )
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
