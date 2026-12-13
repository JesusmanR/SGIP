// Textos de la franja de módulos y de los beneficios de la landing. Viven aquí, y no en el
// componente, para cambiarlos sin tocar la página; los íconos son nombres de componentes/comun/Icono.jsx
// y los tonos, los de las fichas (morado, verde, naranja, azul).

export const MODULOS = [
  ['box', 'Inventario'],
  ['cash', 'Caja'],
  ['invoice', 'Cotizaciones'],
  ['truck', 'Domicilios'],
  ['chart', 'Informes'],
  ['catalog', 'Catálogo con QR'],
]

export const BENEFICIOS = [
  {
    icono: 'box', tono: 'morado', titulo: 'Inventario siempre al día',
    texto: 'Existencias, alertas de reposición y movimientos de cada referencia, en tiempo real.',
  },
  {
    icono: 'cash', tono: 'verde', titulo: 'Vende rápido en la caja',
    texto: 'Cobra en efectivo, tarjeta o transferencia, con recibo y cierre de turno.',
  },
  {
    icono: 'tag', tono: 'naranja', titulo: 'Precios del proveedor en un clic',
    texto: 'Importa su lista de precios y SGIP recalcula tus precios de venta con tus márgenes.',
  },
  {
    icono: 'chart', tono: 'azul', titulo: 'Decisiones con datos',
    texto: 'Informes de ventas e inventario, con descarga en Excel.',
  },
]
