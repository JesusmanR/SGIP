// Planes que muestra la landing. Es el único sitio donde viven nombres, precios y características:
// para cambiar un precio se edita este archivo y ningún componente.
// `precio` va en pesos colombianos enteros, al mes y sin IVA; la pantalla lo escribe con PESOS.

/** @type {{ nombre: string, precio: number, descripcion: string, caracteristicas: string[], destacado?: boolean }[]} */
export const PLANES = [
  {
    nombre: 'Emprende',
    precio: 39900,
    descripcion: 'Para negocios que empiezan a organizar su operación.',
    caracteristicas: [
      '2 usuarios',
      'Hasta 1.000 productos',
      'Caja con recibo',
      'Clientes y proveedores',
      'Cotizaciones',
      'Control de inventario',
    ],
  },
  {
    nombre: 'Crece',
    precio: 89900,
    destacado: true,
    descripcion: 'Para equipos que necesitan vender y controlar más.',
    caracteristicas: [
      '5 usuarios',
      'Hasta 5.000 productos',
      'Todo lo de Emprende',
      'Importar listas de precios',
      'Informes con descarga en Excel',
      'Domicilios y encargos',
    ],
  },
  {
    nombre: 'Pro',
    precio: 179900,
    descripcion: 'Control completo para negocios en expansión.',
    caracteristicas: [
      '15 usuarios',
      'Productos ilimitados',
      'Todo lo de Crece',
      'Catálogo con código QR',
      'Órdenes de compra',
      'Soporte prioritario',
    ],
  },
]
