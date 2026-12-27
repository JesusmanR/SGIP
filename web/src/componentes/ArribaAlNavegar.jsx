// Al pasar a otra página, la ventana no debe heredar el desplazamiento de la anterior. App lo monta una vez,
// antes de las rutas. La ventana es el único contenedor que se desplaza, también dentro del armazón.
import { useLayoutEffect, useRef } from 'react'
import { useLocation, useNavigationType } from 'react-router'

/** Lleva la ventana arriba cuando cambia la ruta, salvo con atrás/adelante (POP), que restaura el navegador. */
export default function ArribaAlNavegar() {
  const { pathname } = useLocation()
  const tipo = useNavigationType()
  const anterior = useRef(pathname)

  // De layout: corre antes de que la página nueva mueva su foco o su desplazamiento en sus propios efectos.
  useLayoutEffect(() => {
    // Sin cambio de ruta (la primera carga, un ancla, otra búsqueda) no se toca nada.
    if (anterior.current === pathname) return
    anterior.current = pathname
    // 'instant' y no el valor por omisión: la landing pide desplazamiento suave en <html> (landing.css).
    if (tipo !== 'POP') window.scrollTo({ top: 0, left: 0, behavior: 'instant' })
  }, [pathname, tipo])

  return null
}
