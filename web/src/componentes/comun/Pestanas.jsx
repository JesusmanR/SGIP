import { useId } from 'react'
import '../../estilos/comun.css'

/**
 * Pestañas con el teclado de siempre: las flechas cambian de pestaña y solo la activa entra con Tab.
 * `pestanas` es `[{ id, titulo }]`; el contenido de la activa va como hijo, dentro de su panel.
 */
export default function Pestanas({ etiqueta, pestanas, activa, alCambiar, children }) {
  const base = useId()

  function alTeclear(evento) {
    // 1. Se ubica la pestaña activa; 2. las flechas eligen la siguiente o la anterior (circular);
    // 3. se cambia la pestaña y se lleva el foco a su botón.
    const i = pestanas.findIndex((p) => p.id === activa)
    let siguiente = null
    if (evento.key === 'ArrowRight') siguiente = pestanas[(i + 1) % pestanas.length]
    else if (evento.key === 'ArrowLeft') siguiente = pestanas[(i - 1 + pestanas.length) % pestanas.length]
    if (!siguiente) return
    evento.preventDefault()
    alCambiar(siguiente.id)
    document.getElementById(`${base}-${siguiente.id}`)?.focus()
  }

  return (
    <div className="pestanas">
      <div role="tablist" aria-label={etiqueta} className="pestanas-lista" onKeyDown={alTeclear}>
        {pestanas.map((p) => (
          <button
            key={p.id} id={`${base}-${p.id}`} type="button" role="tab" className="pestana"
            aria-selected={p.id === activa} aria-controls={`${base}-panel`} tabIndex={p.id === activa ? 0 : -1}
            onClick={() => alCambiar(p.id)}
          >
            {p.titulo}
          </button>
        ))}
      </div>
      <div role="tabpanel" id={`${base}-panel`} aria-labelledby={`${base}-${activa}`}>{children}</div>
    </div>
  )
}
