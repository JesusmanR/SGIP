/**
 * Todas las fechas de la aplicación se escriben desde aquí, con los meses
 * escritos a mano (`6 nov 2026`) y no con `Intl`: según el motor, el mes sale
 * con punto, con «de» o como «sept», y la pantalla mostraría la misma fecha
 * escrita de dos formas.
 *
 * Fechas de vigencia: el backend manda y recibe `LocalDate` (`2026-11-06`),
 * un día sin hora ni zona.
 *
 * Los días se calculan en hora de Bogotá (UTC-5 fija, sin horario de verano; el
 * backend hace lo mismo, ADR-0031), no en la zona del navegador: «hoy» sale
 * del instante UTC menos cinco horas, sin `Intl`. Así un cajero con el equipo
 * en otra zona ve el mismo día que el servidor. Mostrar un instante ya
 * guardado (`fechaHora`, `fechaCorta`) sigue usando la zona del navegador.
 *
 * Dos trampas que esto evita. `new Date('2026-11-06')` es medianoche UTC, que
 * en Colombia es el 5 a las 7 de la noche, y `toISOString()` da el día
 * siguiente desde las 7 de la noche. Aquí un día se interpreta sin zona
 * (`sumarDias` opera en UTC puro sobre el día escrito).
 */
const dos = (n) => String(n).padStart(2, '0')

// Bogotá es UTC-5 todo el año (Colombia no usa horario de verano): cinco horas en milisegundos.
const DESFASE_BOGOTA_MS = 5 * 60 * 60 * 1000

/** El instante como componentes UTC de la hora de Bogotá (se leen con los métodos `getUTC*`). */
const enBogota = (ahora) => new Date(ahora.getTime() - DESFASE_BOGOTA_MS)

/** La hora del día en Bogotá (0-23) de un instante. */
export const horaEnBogota = (ahora) => enBogota(ahora).getUTCHours()

/** Hoy, en hora de Bogotá, como `AAAA-MM-DD`. */
export function hoyISO(ahora = new Date()) {
  const b = enBogota(ahora)
  return `${b.getUTCFullYear()}-${dos(b.getUTCMonth() + 1)}-${dos(b.getUTCDate())}`
}

/** Ahora, en hora de Bogotá, como `AAAA-MM-DDTHH:mm`. */
export function ahoraISO(ahora = new Date()) {
  const b = enBogota(ahora)
  return `${hoyISO(ahora)}T${dos(b.getUTCHours())}:${dos(b.getUTCMinutes())}`
}

/** El día `n` días después (o antes, si es negativo) de otro, sin pasar por la zona horaria. */
export function sumarDias(iso, n) {
  const [a, m, d] = iso.split('-').map(Number)
  const f = new Date(Date.UTC(a, m - 1, d + n))
  return `${f.getUTCFullYear()}-${dos(f.getUTCMonth() + 1)}-${dos(f.getUTCDate())}`
}

/** Nombres cortos de los meses, escritos a mano para que no dependan del motor del navegador. */
export const MESES = ['ene', 'feb', 'mar', 'abr', 'may', 'jun', 'jul', 'ago', 'sep', 'oct', 'nov', 'dic']

/** `6 nov 2026`, o `—` si no hay fecha. */
export function fechaDia(iso) {
  // 1. Se valida el formato AAAA-MM-DD; algo distinto (nulo, texto libre) se muestra como «—».
  // 2. Se arma «día mes año» con el mes en letras.
  const partes = /^(\d{4})-(\d{2})-(\d{2})$/.exec(iso ?? '')
  if (!partes) return '—'
  const mes = MESES[Number(partes[2]) - 1]
  if (!mes) return '—'
  return `${Number(partes[3])} ${mes} ${partes[1]}`
}

/** Dónde está una regla en el tiempo: rige, va a empezar o ya terminó. */
export function estadoDeVigencia(regla, hoy) {
  if (regla.vigente) return 'rige'
  return regla.vigenteDesde > hoy ? 'proxima' : 'cerrada'
}

/** El tono de insignia de cada estado de vigencia. */
export const TONO_DE_VIGENCIA = { rige: 'exito', proxima: 'info', cerrada: 'apagado' }

/** «Desde el 1 ene 2026» o «Del 1 ene 2026 al 30 jun 2026». */
export function textoDeVigencia(regla) {
  return regla.vigenteHasta
    ? `Del ${fechaDia(regla.vigenteDesde)} al ${fechaDia(regla.vigenteHasta)}`
    : `Desde el ${fechaDia(regla.vigenteDesde)}`
}
