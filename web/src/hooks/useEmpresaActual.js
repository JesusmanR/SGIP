import { useEffect, useState } from 'react'
import { obtenerEmpresaActual } from '../servicios/empresaActual.js'
import { leerSesion } from '../servicios/sesion.js'

const SIN_EMPRESA = { empresa: null, cargando: false, error: null }

/**
 * La empresa de la sesión: `{ empresa, cargando, error }`. Se pide una vez por usuario (la caché
 * vive en el servicio). El administrador de la plataforma no pertenece a una empresa: no pide nada.
 */
export function useEmpresaActual(rol) {
  const aplica = Boolean(rol) && rol !== 'SUPER_ADMIN'
  const usuarioId = leerSesion()?.usuarioId ?? null
  const [estado, setEstado] = useState({ empresa: null, cargando: true, error: null, clave: usuarioId })

  useEffect(() => {
    if (!aplica) return undefined
    let vigente = true
    setEstado({ empresa: null, cargando: true, error: null, clave: usuarioId })
    obtenerEmpresaActual(usuarioId).then(
      (empresa) => { if (vigente) setEstado({ empresa, cargando: false, error: null, clave: usuarioId }) },
      (error) => { if (vigente) setEstado({ empresa: null, cargando: false, error, clave: usuarioId }) },
    )
    return () => { vigente = false }
  }, [aplica, usuarioId])

  if (!aplica) return SIN_EMPRESA
  const { empresa, cargando, error } = estado
  return { empresa, cargando, error }
}
