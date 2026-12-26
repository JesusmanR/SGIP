import { useSyncExternalStore } from 'react'

/** Avisa cada vez que cambia `data-tema` en <html>, que es donde lo pone `servicios/tema.js`. */
function observarTema(avisar) {
  const observador = new MutationObserver(avisar)
  observador.observe(document.documentElement, { attributes: true, attributeFilter: ['data-tema'] })
  return () => observador.disconnect()
}

function esOscuro() {
  return document.documentElement.getAttribute('data-tema') === 'oscuro'
}

/** `true` en modo oscuro; sigue el cambio en vivo, lo haga quien lo haga. */
export function useTemaOscuro() {
  return useSyncExternalStore(observarTema, esOscuro)
}
