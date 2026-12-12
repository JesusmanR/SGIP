import { horaEnBogota } from './fechas.js'

/**
 * El saludo del panel según la hora de Bogotá: buenos días de 5:00 a 11:59,
 * buenas tardes de 12:00 a 18:59 y buenas noches el resto. Con nombre, solo el
 * primero («Ana María Ruiz» → «Ana»); sin nombre, el saludo va sin coma.
 */
export function saludoSegunHora(ahora, nombre) {
  const hora = horaEnBogota(ahora)
  const saludo = hora >= 5 && hora < 12 ? 'Buenos días' : hora >= 12 && hora < 19 ? 'Buenas tardes' : 'Buenas noches'
  const primero = String(nombre ?? '').trim().split(/\s+/)[0]
  return primero ? `${saludo}, ${primero}` : saludo
}
