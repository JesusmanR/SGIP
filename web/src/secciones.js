/**
 * Tabla única de secciones: de aquí salen el menú y las guardas de ruta.
 * No hay otra lista de permisos en el front.
 *
 * Es comodidad, no seguridad: el backend responde 403 a quien no
 * corresponde. Los roles salen de los controladores del backend:
 * - /catalogo y /empresa (lectura) no restringen rol, pero leen de la
 *   empresa de la sesión, y SUPER_ADMIN no pertenece a ninguna; por eso
 *   solo los ven los roles de empresa.
 * - /plataforma/* es de SUPER_ADMIN.
 * - /caja la usan quienes venden: administrador y vendedor, nunca CLIENTE. Sus subpantallas
 *   mandan por separado: domicilios y devoluciones las usan quienes venden; turnos, encargos
 *   y medios de pago son solo del administrador. El cierre del turno y los cierres propios no
 *   tienen entrada: cuelgan de /caja.
 * - Todo lo demás es de ADMINISTRADOR.
 */
// Grupos de roles reutilizados en la tabla de abajo.
const ADMIN = ['ADMINISTRADOR']
const VENDEN = ['ADMINISTRADOR', 'VENDEDOR']
const DE_EMPRESA = ['ADMINISTRADOR', 'VENDEDOR', 'CLIENTE']
const PLATAFORMA = ['SUPER_ADMIN']

/** Cada sección: ruta, ícono (nombre de `Icono`), texto del menú, roles que la ven y grupo del menú lateral y, si el plan la condiciona, la `funcion` que debe incluir. */
export const secciones = [
  { ruta: '/caja', icono: 'cart', etiqueta: 'Caja', roles: VENDEN, grupo: 'Operación' },
  { ruta: '/caja/domicilios', icono: 'truck', etiqueta: 'Domicilios', roles: VENDEN, grupo: 'Operación', funcion: 'DOMICILIOS' },
  { ruta: '/caja/devoluciones', icono: 'return', etiqueta: 'Devoluciones', roles: VENDEN, grupo: 'Operación' },
  { ruta: '/cotizaciones', icono: 'invoice', etiqueta: 'Cotizaciones', roles: VENDEN, grupo: 'Operación' },
  { ruta: '/caja/encargos', icono: 'clock', etiqueta: 'Encargos', roles: ADMIN, grupo: 'Operación', funcion: 'ENCARGOS' },
  { ruta: '/caja/turnos', icono: 'cash', etiqueta: 'Turnos de caja', roles: ADMIN, grupo: 'Operación' },
  { ruta: '/panel', icono: 'grid', etiqueta: 'Panel', roles: ADMIN, grupo: 'Operación' },
  { ruta: '/informes', icono: 'chart', etiqueta: 'Informes', roles: ADMIN, grupo: 'Operación', funcion: 'INFORMES' },
  { ruta: '/catalogo', icono: 'catalog', etiqueta: 'Catálogo', roles: DE_EMPRESA, grupo: 'Operación' },
  { ruta: '/catalogo-qr', icono: 'qr', etiqueta: 'Catálogo QR', roles: ADMIN, grupo: 'Operación', funcion: 'CATALOGO_QR' },
  { ruta: '/clientes', icono: 'users', etiqueta: 'Clientes', roles: VENDEN, grupo: 'Operación' },
  { ruta: '/importar', icono: 'upload', etiqueta: 'Importar precios', roles: ADMIN, grupo: 'Operación', funcion: 'IMPORTAR_PRECIOS' },
  { ruta: '/proveedores', icono: 'building', etiqueta: 'Proveedores', roles: ADMIN, grupo: 'Compras' },
  { ruta: '/compras', icono: 'box', etiqueta: 'Órdenes de compra', roles: ADMIN, grupo: 'Compras', funcion: 'ORDENES_COMPRA' },
  { ruta: '/inventario', icono: 'swap', etiqueta: 'Inventario', roles: ADMIN, grupo: 'Inventario' },
  { ruta: '/precios', icono: 'percent', etiqueta: 'Reglas de ganancia', roles: ADMIN, grupo: 'Configuración' },
  { ruta: '/impuestos', icono: 'tag', etiqueta: 'Impuestos', roles: ADMIN, grupo: 'Configuración' },
  { ruta: '/caja/medios-pago', icono: 'card', etiqueta: 'Medios de pago', roles: ADMIN, grupo: 'Configuración' },
  { ruta: '/usuarios', icono: 'user', etiqueta: 'Usuarios', roles: ADMIN, grupo: 'Configuración' },
  { ruta: '/mi-plan', icono: 'shield', etiqueta: 'Mi plan', roles: ADMIN, grupo: 'Configuración' },
  { ruta: '/empresa', icono: 'settings', etiqueta: 'Mi empresa', roles: DE_EMPRESA, grupo: 'Configuración' },
  { ruta: '/plataforma/empresas', icono: 'building', etiqueta: 'Empresas', roles: PLATAFORMA, grupo: 'Plataforma' },
  { ruta: '/plataforma/tributario', icono: 'tag', etiqueta: 'Datos tributarios', roles: PLATAFORMA, grupo: 'Plataforma' },
]

/**
 * La sección a la que pertenece una ruta o subruta, si alguna. Gana la más específica:
 * `/caja/turnos` es del administrador aunque `/caja` sea de quien vende.
 */
export function seccionDe(ruta) {
  return secciones
    .filter((s) => ruta === s.ruta || ruta.startsWith(`${s.ruta}/`))
    .reduce((mejor, s) => (!mejor || s.ruta.length > mejor.ruta.length ? s : mejor), undefined)
}

/** Si el rol puede ver la ruta (o cualquier subruta suya). Sin rol, nada. */
export function puedeVer(ruta, rol) {
  if (!rol) return false
  return seccionDe(ruta)?.roles.includes(rol) ?? false
}

/** Las secciones del rol, en el orden de la tabla. */
export function seccionesDe(rol) {
  return rol ? secciones.filter((s) => s.roles.includes(rol)) : []
}

// Texto legible de cada rol para mostrar en pantalla.
const ROLES = {
  ADMINISTRADOR: 'Administrador',
  VENDEDOR: 'Vendedor',
  CLIENTE: 'Cliente',
  SUPER_ADMIN: 'Super administrador',
}

/** El rol en palabras, para mostrarlo; un rol desconocido se muestra tal cual. */
export function etiquetaDeRol(rol) {
  return ROLES[rol] ?? rol ?? ''
}
