/** El plazo de pago en palabras: cero días es de contado. */
/** Plazo de pago en palabras: 0 días es «De contado». */
export const textoDePlazo = (dias) => (dias === 0 ? 'De contado' : `${dias} días`)
