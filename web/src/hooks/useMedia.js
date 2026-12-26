import { useCallback, useSyncExternalStore } from 'react'

/**
 * Si la consulta CSS se cumple ahora, y sigue sus cambios. Para lo que el CSS no puede hacer solo, como cambiar
 * el orden del HTML. Sin `matchMedia` (jsdom) es `false`: el diseño de escritorio.
 */
export function useMedia(consulta) {
  const observar = useCallback((avisar) => {
    const media = window.matchMedia?.(consulta)
    media?.addEventListener('change', avisar)
    return () => media?.removeEventListener('change', avisar)
  }, [consulta])
  return useSyncExternalStore(observar, () => Boolean(window.matchMedia?.(consulta).matches))
}
