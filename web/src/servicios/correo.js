/** La forma de un correo de contacto o de quien crea otra persona: algo, una arroba y un dominio con punto. */
export const FORMA_DE_CORREO = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

// Letras (con las tildes y la ñ), números y nada más: así quedan fuera, sin nombrarlos, los espacios duros y los
// caracteres que no se ven, que el servidor rechaza en el correo de una cuenta.
const LETRA = 'A-Za-z0-9À-ÖØ-öø-ÿ'
const TROZO = `[${LETRA}!#$%&'*+/=?^_\`{|}~-]+`
const ETIQUETA = `[${LETRA}](?:[${LETRA}-]{0,61}[${LETRA}])?`

/**
 * La forma del correo con el que alguien abre su propia cuenta. Es más estricta que la de contacto porque con él se
 * vuelve a entrar: sin puntos seguidos ni en los bordes, y con un dominio completo que termina en dos letras o más.
 *
 * Tiene que rechazar todo lo que rechaza `SolicitudRegistro` en el servidor (su expresión y la validación `@Email`):
 * lo que se le escape sale como un aviso general, no junto al campo.
 */
export const FORMA_DE_CORREO_DE_CUENTA = new RegExp(
  `^(?=[^@]{1,64}@)${TROZO}(?:\\.${TROZO})*@(?:${ETIQUETA}\\.)+[${LETRA}][${LETRA}-]{0,61}[${LETRA}]$`,
)
