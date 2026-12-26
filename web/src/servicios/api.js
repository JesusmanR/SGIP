/**
 * Capa de acceso al backend (front -> API REST `/api/v1`).
 *
 * Aquí viven tres cosas: `pedir` (JSON con la sesión), `subir`/`descargar` (archivos) y el
 * objeto `api`, que da un nombre de negocio a cada endpoint. Las pantallas nunca llaman
 * a `fetch` directamente: usan `api.xxx(...)`, y los módulos de `./api/*.js` extienden
 * este mismo objeto con los endpoints de cada área (caja, compras, usuarios...).
 * Habla con `sesion.js` para leer el usuario y borrar la sesión cuando el servidor dice 401.
 */
import { vaciarLogo } from './logoEnMemoria.js'
import { leerSesion, borrarSesion } from './sesion.js'

/**
 * Único punto por el que el front habla con el backend.
 *
 * Centralizarlo tiene dos razones concretas: la cabecera de autorización
 * se arma en un solo sitio, y un 401 se traduce en un cierre de sesión
 * en lugar de en un error raro en mitad de una pantalla.
 */
/** Evento de `window` que `pedir` lanza cuando el servidor rechaza algo por el plan (403 PLAN_NO_INCLUYE). */
export const EVENTO_PLAN_RECHAZADO = 'sgip:plan-rechazado'
/** Evento que se lanza cuando el plan de la empresa cambió o se pidió otro: lo guardado en pantalla hay que volver a pedirlo. */
export const EVENTO_PLAN_CAMBIADO = 'sgip:plan-cambiado'

export class ErrorApi extends Error {
  /**
   * `tipo` es el `type` del ProblemDetail. Un mismo estado tiene varias causas
   * (un 409 puede ser un código repetido o un producto que cambió), y el estado
   * solo no dice cuál: quien necesite distinguirlas mira el tipo.
   */
  constructor(estado, detalle, tipo, titulo, codigo, cuerpo) {
    super(detalle)
    this.estado = estado
    this.tipo = tipo
    this.titulo = titulo
    // `codigo` es el del cuerpo del error (PLAN_NO_INCLUYE, LIMITE_PLAN): distingue causas dentro de un mismo estado.
    this.codigo = codigo
    // El ProblemDetail completo, para los datos que traen algunos errores (el correo y el nombre del 404 SIN_CUENTA).
    this.cuerpo = cuerpo
  }
}

/**
 * La cookie httpOnly lleva la sesión; el servidor solo la acepta junto con
 * el usuario que la abrió, una cabecera que un formulario ajeno no puede fijar.
 * Nunca se manda Authorization: el servidor lo prefiere a la cookie y no vuelve a ella.
 */
function cabecerasDeSesion(sesion) {
  return sesion?.usuarioId != null ? { 'X-SGIP-Usuario': String(sesion.usuarioId) } : {}
}

/**
 * Subida de archivos. No pone Content-Type a propósito: con FormData lo
 * fija el navegador, y tiene que incluir el «boundary» que separa las
 * partes. Escribirlo a mano rompe la petición de una forma que el
 * servidor reporta como «no llegó ningún archivo».
 */
async function subir(ruta, archivo) {
  const sesion = leerSesion()
  // 1. Se arma el multipart con el archivo bajo el nombre `archivo`, que es el que espera el backend.
  const cuerpo = new FormData()
  cuerpo.append('archivo', archivo)

  // 2. La sesión viaja en la cookie; el usuario se declara aparte (la ruta puede ser pública).
  const cabeceras = cabecerasDeSesion(sesion)

  // 3. Se envía; un 401 cierra la sesión y cualquier otro fallo se traduce en un ErrorApi con el mensaje del servidor.
  const respuesta = await fetch(`/api/v1${ruta}`, { method: 'POST', headers: cabeceras, credentials: 'same-origin', body: cuerpo })
  if (respuesta.status === 401) {
    borrarSesion()
    throw new ErrorApi(401, 'La sesión expiró. Vuelve a entrar.')
  }
  if (!respuesta.ok) {
    let detalle = 'No se pudo subir el archivo.'
    try {
      const json = await respuesta.json()
      if (json?.detail) detalle = json.detail
    } catch {
      // Sin cuerpo JSON queda el mensaje genérico.
    }
    throw new ErrorApi(respuesta.status, detalle)
  }
  // 4. Todo bien: se devuelve el JSON de la respuesta (por ejemplo, la imagen o la carga creada).
  return respuesta.json()
}

/**
 * Trae una imagen protegida y devuelve una URL que <img> puede usar.
 *
 * Hace falta porque una etiqueta <img src> no manda cabeceras: el
 * navegador la pide por su cuenta, sin X-SGIP-Usuario, y el backend la
 * rechaza por anónima. Con fetch sí se puede autenticar, y el resultado
 * se envuelve en una URL de objeto.
 *
 * Quien la pide es responsable de liberarla con URL.revokeObjectURL
 * cuando deje de usarla: mientras no se haga, el navegador conserva esos
 * bytes en memoria.
 */
export async function imagenAutenticada(ruta) {
  const sesion = leerSesion()
  const cabeceras = cabecerasDeSesion(sesion)

  const respuesta = await fetch(ruta, { headers: cabeceras, credentials: 'same-origin' })
  if (!respuesta.ok) {
    // A diferencia del resto, un 401 aquí NO cierra la sesión. Una imagen
    // que no carga no demuestra que la sesión caducó, y echar al usuario
    // por una miniatura rota es peor que mostrar la miniatura rota. Si la
    // sesión de verdad expiró, la próxima llamada de datos lo detecta.
    throw new ErrorApi(respuesta.status, 'No se pudo cargar la imagen.')
  }
  return URL.createObjectURL(await respuesta.blob())
}

/**
 * Descarga un archivo binario protegido y lo guarda con el nombre que manda el servidor.
 *
 * Como `imagenAutenticada`, un 401 NO cierra la sesión: una descarga que falla no
 * demuestra que la sesión caducó, y la próxima llamada de datos lo detecta. El nombre
 * sale de `Content-Disposition`; sin él queda `respaldo`.
 */
async function descargar(ruta, respaldo, falla) {
  const sesion = leerSesion()
  const cabeceras = cabecerasDeSesion(sesion)

  // 1. Se pide el archivo con fetch (un enlace normal no podría llevar X-SGIP-Usuario).
  // 2. Si falla, se intenta leer el motivo del ProblemDetail para mostrarlo.
  const respuesta = await fetch(ruta, { headers: cabeceras, credentials: 'same-origin' })
  if (!respuesta.ok) {
    let detalle = falla
    let tipo
    try {
      const cuerpo = await respuesta.json()
      if (cuerpo?.detail) detalle = cuerpo.detail
      tipo = cuerpo?.type
    } catch {
      // Sin cuerpo JSON queda el mensaje genérico.
    }
    throw new ErrorApi(respuesta.status, detalle, tipo)
  }

  // 3. Se convierte el binario en una URL temporal y se simula un clic en un <a download>
  //    para que el navegador lo guarde con el nombre que mandó el servidor.
  const disposicion = respuesta.headers?.get('Content-Disposition') ?? ''
  const url = URL.createObjectURL(await respuesta.blob())
  const enlace = document.createElement('a')
  enlace.href = url
  enlace.download = nombreDe(disposicion) ?? respaldo
  document.body.appendChild(enlace)
  try {
    enlace.click()
  } finally {
    enlace.remove()
    // Revocar al instante puede cortar la descarga en Safari y navegadores viejos.
    setTimeout(() => URL.revokeObjectURL(url), 0)
  }
}

/** El nombre de `Content-Disposition`; solo `filename*=` viene codificado y un `%` roto no debe fallar. */
function nombreDe(disposicion) {
  const coincide = /filename(\*?)=(?:UTF-8'')?"?([^";]+)"?/i.exec(disposicion)
  if (!coincide) return undefined
  const crudo = coincide[2].trim()
  if (!coincide[1]) return crudo
  try {
    return decodeURIComponent(crudo)
  } catch {
    return crudo
  }
}

/**
 * Rutas que se piden sin sesión: no llevan X-SGIP-Usuario y un 401 o un 400 en
 * ellas no cierra la sesión que la pestaña aún guarde. Con una cookie viva el servidor
 * podría autenticar con ella (y quien tiene el cambio de clave pendiente recibiría
 * un 403), justo cuando la persona intenta entrar, registrarse o recuperar su acceso.
 */
const RUTAS_PUBLICAS = new Set([
  '/auth/login', '/auth/registro', '/auth/recuperacion', '/auth/recuperacion/confirmar',
  // La entrada con Google (ADR-0041): un 401 suyo es «esa cuenta de Google no sirvió», no «la sesión expiró».
  '/auth/google', '/auth/google/ingreso', '/auth/registro/google',
])

/**
 * Llamada JSON al backend: agrega la cabecera del usuario, serializa el cuerpo y traduce los fallos.
 *
 * @param ruta ruta relativa a `/api/v1` (por ejemplo `/productos`).
 * @param opciones lo de `fetch` (`method`, `headers`) más `body`, que aquí es un objeto JS.
 * @returns el JSON de la respuesta, o `null` si el servidor contestó 204 (sin contenido).
 * @throws ErrorApi con el estado HTTP y el `detail` del ProblemDetail cuando la respuesta no es 2xx.
 */
export async function pedir(ruta, opciones = {}) {
  const sesion = leerSesion()
  const cabeceras = { ...opciones.headers }
  if (opciones.body !== undefined) cabeceras['Content-Type'] = 'application/json'
  // Las rutas públicas no llevan X-SGIP-Usuario (ver RUTAS_PUBLICAS): con el cambio de
  // contraseña pendiente (o la empresa en modo de consulta) el servidor
  // respondería 403 a quien intenta entrar de nuevo, como sí mismo o como otra cuenta.
  const publica = RUTAS_PUBLICAS.has(ruta)
  if (!publica) Object.assign(cabeceras, cabecerasDeSesion(sesion))

  // 1. Se manda la petición; el cuerpo, si existe, viaja como JSON.
  // 2. Se revisa la respuesta: un 401 (fuera de las rutas públicas) cierra la sesión y cualquier otro estado no 2xx se traduce en ErrorApi.
  const respuesta = await fetch(`/api/v1${ruta}`, {
    ...opciones,
    headers: cabeceras,
    credentials: 'same-origin',
    body: opciones.body === undefined ? undefined : JSON.stringify(opciones.body),
  })

  // Un 401 de una ruta pública significa «credenciales incorrectas», no «sesión
  // caducada». Si entrara aquí, un intento fallido borraría la sesión que
  // la pestaña ya tuviera; por eso cae en el tratamiento general de abajo.
  if (respuesta.status === 401 && !publica) {
    // La sesión caducó o alguien cerró la sesión desde otro dispositivo.
    borrarSesion()
    throw new ErrorApi(401, 'La sesión expiró. Vuelve a entrar.')
  }

  if (!respuesta.ok) {
    // El backend responde con ProblemDetail, que trae «detail».
    let detalle = 'No se pudo completar la operación.'
    let tipo
    let titulo
    let codigo
    let cuerpo
    try {
      cuerpo = await respuesta.json()
      if (cuerpo?.detail) detalle = cuerpo.detail
      tipo = cuerpo?.type
      titulo = cuerpo?.title
      codigo = cuerpo?.codigo
    } catch {
      // Una respuesta sin cuerpo JSON deja el mensaje genérico.
    }
    // El plan que la pantalla tenía guardado ya no es el real: se avisa para que lo vuelva a pedir.
    // Es un evento y no una llamada directa para no crear un ciclo con `empresaActual.js`, que usa `api`.
    if (respuesta.status === 403 && codigo === 'PLAN_NO_INCLUYE') {
      globalThis.dispatchEvent?.(new Event(EVENTO_PLAN_RECHAZADO))
    }
    throw new ErrorApi(respuesta.status, detalle, tipo, titulo, codigo, cuerpo ?? undefined)
  }

  // 3. Éxito: 204 no trae cuerpo; en cualquier otro caso se devuelve el JSON.
  if (respuesta.status === 204) return null
  return respuesta.json()
}

/**
 * Arma la cadena de consulta descartando lo que no se eligió.
 *
 * Mandar `categoria=` vacío no es lo mismo que no mandarla: el backend
 * recibiría una cadena en lugar de nulo y el filtro dejaría de anularse
 * a sí mismo. Se descartan nulo, indefinido y cadena vacía; el cero no,
 * porque es un identificador válido en otras consultas.
 */
function consulta(parametros) {
  const partes = Object.entries(parametros)
    .filter(([, valor]) => valor !== null && valor !== undefined && valor !== '')
    .map(([clave, valor]) => `${clave}=${encodeURIComponent(valor)}`)
  return partes.length === 0 ? '' : `?${partes.join('&')}`
}

/**
 * Catálogo de endpoints del backend con nombre de negocio. Cada entrada es una función que
 * devuelve una promesa con el JSON de la respuesta (o lanza ErrorApi). Los módulos de
 * `./api/*.js` le añaden más endpoints con `Object.assign`.
 */
export const api = {
  entrar: (correo, clave) => pedir('/auth/login', { method: 'POST', body: { correo, clave } }),
  // Registrar el propio negocio (pública). Responde lo mismo que el ingreso: la persona queda dentro.
  registrar: (datos) => pedir('/auth/registro', { method: 'POST', body: datos }),
  // La entrada con Google (públicas). La configuración trae `{ clienteId }`, null si no hay ID.
  configuracionGoogle: () => pedir('/auth/google'),
  // Con 200 la persona queda dentro, como en `entrar`; con 404 SIN_CUENTA aún no tiene negocio.
  entrarConGoogle: (credencial) => pedir('/auth/google/ingreso', { method: 'POST', body: { credencial } }),
  // Los datos del negocio con la credencial en lugar del correo y la clave.
  registrarConGoogle: (datos) => pedir('/auth/registro/google', { method: 'POST', body: datos }),

  // El panel de indicadores (P-02) en una sola llamada. No son cinco,
  // una por tarjeta, para que las cinco cifras vengan del mismo
  // instante: con cinco peticiones el conteo de agotadas podría ser de
  // antes de un movimiento y la tabla de críticas de después, y la
  // pantalla mostraría dos verdades que no concuerdan.
  panel: () => pedir('/panel'),
  // Recuperar la contraseña (públicas). La solicitud responde siempre lo mismo,
  // exista o no el correo; la confirmación, 400 si el código no sirve.
  pedirCodigoRecuperacion: (correo) =>
    pedir('/auth/recuperacion', { method: 'POST', body: { correo } }),
  confirmarRecuperacion: ({ correo, codigo, nueva }) =>
    pedir('/auth/recuperacion/confirmar', { method: 'POST', body: { correo, codigo, nueva } }),
  salir: () => pedir('/auth/logout', { method: 'POST' }),
  // Los errores de contraseña llegan como 400 y no como 401, y es a
  // propósito: un 401 hace que `pedir` dé por expirada la sesión y la
  // borre, y equivocarse al teclear no debe echar a nadie.
  cambiarClave: (claveActual, claveNueva) =>
    pedir('/auth/clave', { method: 'POST', body: { claveActual, claveNueva } }),
  // Una página del catálogo: { elementos, pagina, tamano, total }. La página empieza en 0.
  catalogoPagina: ({ busqueda, categoria, proveedor, estado, pagina } = {}) =>
    pedir(`/productos/lista${consulta({ busqueda, categoria, proveedor, estado, pagina })}`),
  producto: (productoId) => pedir(`/productos/${productoId}`),
  crearProducto: (datos) => pedir('/productos', { method: 'POST', body: datos }),
  editarProducto: (productoId, datos) =>
    pedir(`/productos/${productoId}`, { method: 'PUT', body: datos }),
  categorias: () => pedir('/categorias'),
  crearCategoria: (datos) => pedir('/categorias', { method: 'POST', body: datos }),
  editarCategoria: (categoriaId, datos) =>
    pedir(`/categorias/${categoriaId}`, { method: 'PUT', body: datos }),
  desactivarCategoria: (categoriaId) =>
    pedir(`/categorias/${categoriaId}/desactivar`, { method: 'POST' }),
  proveedores: () => pedir('/proveedores'),

  // Importación de listas de precios (P-07). Son tres llamadas y no una
  // a propósito: subir el archivo lo valida y lo deja registrado sin
  // tocar un solo costo, y aplicar o rechazar es la decisión que la
  // persona toma después de mirar la vista previa.
  cargarLista: (proveedorId, archivo) =>
    subir(`/importaciones?proveedor=${encodeURIComponent(proveedorId)}`, archivo),
  verCarga: (cargaId) => pedir(`/importaciones/${cargaId}`),
  aplicarCarga: (cargaId) =>
    pedir(`/importaciones/${cargaId}/aplicar`, { method: 'POST' }),
  rechazarCarga: (cargaId) =>
    pedir(`/importaciones/${cargaId}/rechazar`, { method: 'POST' }),
  /** La plantilla .xlsx con los productos del proveedor, lista para llenar los costos. */
  descargarPlantilla: (proveedorId) =>
    descargar(`/api/v1/importaciones/plantilla${consulta({ proveedorId })}`,
      'plantilla-precios.xlsx', 'No se pudo descargar la plantilla.'),
  /**
   * Un informe (RF-57, RF-58, RF-59, RF-69): `inventario-valorizado`, `sin-movimiento`,
   * `ventas-netas` o `pendientes-reposicion`. Los filtros vacíos no viajan.
   */
  informe: (nombre, filtros = {}) => pedir(`/informes/${nombre}${consulta(filtros)}`),
  /** El mismo informe en .xlsx, completo y sin paginar, con los filtros de la pantalla. */
  descargarInforme: (nombre, filtros = {}) =>
    descargar(`/api/v1/informes/${nombre}/excel${consulta(filtros)}`,
      'informe.xlsx', 'No se pudo descargar el informe.'),
  empresa: () => pedir('/empresa'),
  /** El administrador pide otro plan (204). Se quita lo guardado de la empresa para que la solicitud se vea sin recargar. */
  solicitarPlan: async (plan) => {
    const respuesta = await pedir('/empresa/plan/solicitud', { method: 'POST', body: { plan } })
    globalThis.dispatchEvent?.(new Event(EVENTO_PLAN_CAMBIADO))
    return respuesta
  },
  /** Los cinco datos de contacto, siempre completos: lo que falte queda en blanco. Nunca el resumen del GET. */
  guardarEmpresa: (d) => pedir('/empresa', {
    method: 'PUT',
    body: {
      nombreComercial: d.nombreComercial, direccion: d.direccion, ciudad: d.ciudad,
      telefono: d.telefono, correoContacto: d.correoContacto,
    },
  }),
  // El PIN de autorización del administrador (caja). Nunca se lee: solo se sabe si ya hay uno.
  estadoPin: () => pedir('/perfil/pin'),
  fijarPin: (pinActual, pinNuevo) =>
    pedir('/perfil/pin', { method: 'PUT', body: { pinActual, pinNuevo } }),
  subirLogo: async (archivo) => {
    const empresa = await subir('/empresa/logo', archivo)
    // El logo guardado en memoria ya es el viejo.
    vaciarLogo()
    return empresa
  },
  subirImagen: (productoId, archivo) => subir(`/productos/${productoId}/imagenes`, archivo),
  imagenesDe: (productoId) => pedir(`/productos/${productoId}/imagenes`),
  borrarImagen: (imagenId) => pedir(`/imagenes/${imagenId}`, { method: 'DELETE' }),
  hacerPrincipal: (imagenId) => pedir(`/imagenes/${imagenId}/principal`, { method: 'POST' }),

  // Cotizaciones (RF-37). El navegador nunca manda precios: el servidor los toma y los congela.
  cotizaciones: ({ estado, q, pagina } = {}) => pedir(`/cotizaciones${consulta({ estado, q, pagina })}`),
  cotizacion: (id) => pedir(`/cotizaciones/${id}`),
  cotizacionPorNumero: (numero) => pedir(`/cotizaciones/numero/${encodeURIComponent(numero)}`),
  crearCotizacion: ({ clienteId, lineas, observaciones }) =>
    pedir('/cotizaciones', { method: 'POST', body: { clienteId, lineas, observaciones } }),
  anularCotizacion: (id, motivo) => pedir(`/cotizaciones/${id}/anulacion`, { method: 'POST', body: { motivo } }),
  descargarCotizacionPdf: (id) =>
    descargar(`/api/v1/cotizaciones/${id}/pdf`, 'cotizacion.pdf', 'No se pudo descargar la cotización.'),
}
