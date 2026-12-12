import { useEffect, useState } from 'react'
import { useEmpresaActual } from '../hooks/useEmpresaActual.js'
import { obtenerLogo } from '../servicios/logo.js'
import { iniciales } from './comun/Avatar.jsx'

/**
 * «Negocio actual»: logo de la empresa o, sin él (o si no carga), sus iniciales.
 * Si /empresa falla se muestran las iniciales «SG»: el resto del menú sigue sirviendo.
 * El administrador de la plataforma no tiene empresa y no la ve.
 */
export default function TarjetaNegocio({ rol }) {
  const { empresa } = useEmpresaActual(rol)
  const [logo, setLogo] = useState(null)
  const logoUrl = empresa?.logoUrl

  useEffect(() => {
    setLogo(null)
    if (!logoUrl) return undefined
    let vigente = true
    // obtenerLogo nunca rechaza: null significa «sin logo» y quedan las iniciales.
    obtenerLogo(logoUrl).then((url) => { if (vigente) setLogo(url) })
    return () => { vigente = false }
  }, [logoUrl])

  if (!rol || rol === 'SUPER_ADMIN') return null
  // GET /empresa no trae `nombre`: el nombre comercial manda y, sin él, la razón social.
  const propio = (empresa?.nombreComercial?.trim() || empresa?.razonSocial?.trim()) ?? ''
  const nombre = propio || 'Mi negocio'
  return (
    <div className="menu-negocio">
      {logo ? <img src={logo} alt="" /> : <span className="menu-negocio-sello" aria-hidden="true">{propio ? iniciales(propio) : 'SG'}</span>}
      <div className="menu-negocio-texto">
        <small>NEGOCIO ACTUAL</small>
        <strong>{nombre}</strong>
      </div>
    </div>
  )
}
