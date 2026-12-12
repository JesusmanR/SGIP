import { api } from './api.js'
import { hoyISO, MESES, sumarDias } from './fechas.js'

const dos = (n) => String(n).padStart(2, '0')

/**
 * Los últimos `cuantos` meses, del más viejo al más nuevo, con el rango de cada
 * uno. El último termina hoy (día de Bogotá). Todo con cadenas `AAAA-MM-DD`,
 * sin `Date` local: el último día de un mes es el día antes del primero del
 * siguiente, así febrero y los bisiestos salen solos.
 */
export function mesesHastaHoy(cuantos = 6, ahora = new Date()) {
  const hoy = hoyISO(ahora)
  const anio = Number(hoy.slice(0, 4))
  const mes = Number(hoy.slice(5, 7)) - 1
  const meses = []
  for (let atras = cuantos - 1; atras >= 0; atras -= 1) {
    const total = anio * 12 + mes - atras
    const a = Math.floor(total / 12)
    const m = total % 12
    const siguiente = total + 1
    const primeroSiguiente = `${Math.floor(siguiente / 12)}-${dos((siguiente % 12) + 1)}-01`
    meses.push({
      clave: `${a}-${dos(m + 1)}`,
      etiqueta: MESES[m],
      desde: `${a}-${dos(m + 1)}-01`,
      hasta: atras === 0 ? hoy : sumarDias(primeroSiguiente, -1),
    })
  }
  return meses
}

/**
 * Las ventas netas de cada uno de los últimos 6 meses: una llamada por mes, todas
 * a la vez. `tamano: 1` porque solo se usa el total, no las filas. Si una falla,
 * todo se rechaza y la gráfica ofrece «Reintentar».
 */
export function cargarVentasPorMes(ahora = new Date(), pedir = api.informe) {
  const meses = mesesHastaHoy(6, ahora)
  return Promise.all(
    meses.map((m) => pedir('ventas-netas', { desde: m.desde, hasta: m.hasta, tamano: 1 })),
  ).then((respuestas) =>
    meses.map((m, i) => ({
      clave: m.clave,
      etiqueta: m.etiqueta,
      neto: Number(respuestas[i]?.totales?.neto) || 0,
    })))
}
