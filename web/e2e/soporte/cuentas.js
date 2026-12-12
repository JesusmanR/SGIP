import { readFileSync } from 'node:fs'
import { fileURLToPath } from 'node:url'

/**
 * Las cuentas de la muestra local. No se copian aquí: se leen de
 * muestra/lib/muestra.sh, que es su único dueño (las repone en cada arranque).
 * Así, si cambian allí, la suite no se queda con unas viejas.
 */
const guion = readFileSync(fileURLToPath(new URL('../../../muestra/lib/muestra.sh', import.meta.url)), 'utf8')

function valor(nombre) {
  const encontrado = new RegExp(`^${nombre}="([^"]*)"`, 'm').exec(guion)
  if (!encontrado) throw new Error(`No encontré ${nombre} en muestra/lib/muestra.sh`)
  return encontrado[1]
}

export const CUENTAS = {
  administrador: { correo: valor('MUESTRA_CORREO_ADMIN'), clave: valor('MUESTRA_CLAVE_ADMIN') },
  vendedor: { correo: valor('MUESTRA_CORREO_VENDEDOR'), clave: valor('MUESTRA_CLAVE_VENDEDOR') },
  plataforma: { correo: valor('MUESTRA_CORREO_PLATAFORMA'), clave: valor('MUESTRA_CLAVE_PLATAFORMA') },
}

export const PIN_ADMINISTRADOR = valor('MUESTRA_PIN_ADMIN')
