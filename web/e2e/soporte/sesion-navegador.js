/**
 * Deja un contexto de Chrome con la sesión que respondió el ingreso, como la deja la pantalla: el token
 * en la cookie httpOnly `sgip_sesion` (solo el servidor la lee) y en sessionStorage la sesión SIN token.
 * `domain` + `path` explícitos: con `url`, Playwright recorta la ruta a su carpeta y `/api` quedaría en `/`.
 */
export async function ponerCookieDeSesion(context, base, token) {
  await context.addCookies([{
    name: 'sgip_sesion',
    value: token,
    domain: new URL(base).hostname,
    path: '/api',
    httpOnly: true,
    sameSite: 'Strict',
  }])
}

/** La sesión tal como la guarda el front: lo que respondió el ingreso, menos el token. */
export function sesionSinToken(sesion) {
  const resto = { ...sesion }
  delete resto.token
  return JSON.stringify(resto)
}
