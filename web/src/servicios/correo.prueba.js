/**
 * El correo con el que se abre una cuenta. Lo que aquí pasa tiene que pasar en el servidor
 * (`SolicitudRegistro`): los casos rechazados son los de `RegistroControladorTest`.
 */
import { describe, expect, it } from 'vitest'
import { FORMA_DE_CORREO_DE_CUENTA } from './correo.js'

const invisible = (codigo) => String.fromCharCode(codigo)

describe('correo de una cuenta', () => {
  it.each([
    'ana@tienda.co', 'Ana@Tienda.CO', 'ana.maria+caja@mi-tienda.com.co', "o'brien_7@tienda.co",
    'josé@tienda.co', 'ana@peña.co', 'ana@xn--pea-3ma.co', `${'a'.repeat(64)}@tienda.co`,
  ])('acepta %s', (correo) => {
    expect(FORMA_DE_CORREO_DE_CUENTA.test(correo)).toBe(true)
  })

  it.each([
    '', 'juan', 'juan@gmail', 'juan@gmail.c', 'juan@gmail.', '@gmail.com', 'juan perez@gmail.com',
    'juan..perez@gmail.com', 'juan.@gmail.com', '.juan@gmail.com', 'juan(x)@gmail.com', 'ju,an@gmail.com',
    'juan@@gmail.com', 'juan@gmail..com', 'juan@-gmail.com', 'juan@gmail-.com', `${'a'.repeat(65)}@tienda.co`,
    `ana@${'b'.repeat(64)}.co`,
  ])('rechaza «%s»', (correo) => {
    expect(FORMA_DE_CORREO_DE_CUENTA.test(correo)).toBe(false)
  })

  it.each([
    0x00a0, 0xfeff, 0x200b, 0x202e, 0x034f, 0x115f, 0x1160, 0x3164, 0xffa0, 0xfe00, 0xfe0f,
  ].map((codigo) => [codigo.toString(16), invisible(codigo)]))('rechaza la letra que no se ve U+%s en cualquier parte', (_, x) => {
    for (const correo of [`an${x}a@tienda.co`, `ana@tien${x}da.co`, `ana@tienda.co${x}`]) {
      expect(FORMA_DE_CORREO_DE_CUENTA.test(correo)).toBe(false)
    }
  })
})
