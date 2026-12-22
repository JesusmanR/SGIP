/**
 * Registra el service worker de SGIP (public/sw.js) para todo el sitio. Con él, si la red falla al abrir o
 * recargar una página, sale un aviso propio en lugar de la página de error del navegador.
 * Nunca lanza: si el navegador no lo admite o el registro falla, la web sigue igual.
 */
export async function registrarServiceWorker(nav = navigator) {
  if (!nav || !('serviceWorker' in nav)) return
  try {
    await nav.serviceWorker.register('/sw.js', { scope: '/' })
  } catch (error) {
    console.warn('SGIP: no se pudo registrar el aviso sin conexión.', error)
  }
}
