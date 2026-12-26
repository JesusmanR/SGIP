import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { api, ErrorApi, imagenAutenticada } from './api.js'
import { estadoDelLogo, guardarLogo } from './logoEnMemoria.js'
import { guardarSesion, haySesion } from './sesion.js'
import { alInvalidarEmpresaActual } from './empresaActual.js'

describe('cliente del API', () => {
  beforeEach(() => {
    sessionStorage.clear()
    global.fetch = vi.fn()
  })
  afterEach(() => { vi.restoreAllMocks() })

  function responder(estado, cuerpo) {
    global.fetch.mockResolvedValue({
      ok: estado >= 200 && estado < 300,
      status: estado,
      json: async () => cuerpo,
    })
  }

  it('un 403 PLAN_NO_INCLUYE invalida la empresa guardada (el plan pudo cambiar) y sigue lanzando el error', async () => {
    const avisar = vi.fn()
    const baja = alInvalidarEmpresaActual(avisar)
    responder(403, { detail: 'Tu plan Emprende no incluye domicilios.', codigo: 'PLAN_NO_INCLUYE', funcion: 'DOMICILIOS', planMinimo: 'CRECE' })
    await expect(api.catalogoPagina()).rejects.toMatchObject({ estado: 403 })
    expect(avisar).toHaveBeenCalledTimes(1)
    baja()
  })

  it('el error del servidor conserva su `codigo` (LIMITE_PLAN se distingue de otros 409)', async () => {
    responder(409, { detail: 'Tu plan Emprende permite 2 usuarios activos.', codigo: 'LIMITE_PLAN' })
    await expect(api.catalogoPagina()).rejects.toMatchObject({ estado: 409, codigo: 'LIMITE_PLAN' })
  })

  it('solicitarPlan manda el plan por POST, invalida la empresa guardada y no devuelve nada (204)', async () => {
    const avisar = vi.fn()
    const baja = alInvalidarEmpresaActual(avisar)
    responder(204, null)
    await expect(api.solicitarPlan('PRO')).resolves.toBeNull()
    const [ruta, opciones] = global.fetch.mock.calls[0]
    expect(ruta).toBe('/api/v1/empresa/plan/solicitud')
    expect(opciones.method).toBe('POST')
    expect(JSON.parse(opciones.body)).toEqual({ plan: 'PRO' })
    expect(avisar).toHaveBeenCalledTimes(1)
    baja()
  })

  it('si la solicitud del plan falla no invalida la empresa', async () => {
    const avisar = vi.fn()
    const baja = alInvalidarEmpresaActual(avisar)
    responder(400, { detail: 'Ese ya es tu plan.' })
    await expect(api.solicitarPlan('CRECE')).rejects.toMatchObject({ estado: 400 })
    expect(avisar).not.toHaveBeenCalled()
    baja()
  })

  it('otro 403 no invalida la empresa', async () => {
    const avisar = vi.fn()
    const baja = alInvalidarEmpresaActual(avisar)
    responder(403, { detail: 'No tienes permiso.' })
    await expect(api.catalogoPagina()).rejects.toMatchObject({ estado: 403 })
    expect(avisar).not.toHaveBeenCalled()
    baja()
  })

  it('no manda cabecera de autorización si no hay sesión', async () => {
    responder(200, [])
    await api.catalogoPagina()
    const [, opciones] = global.fetch.mock.calls[0]
    expect(opciones.headers['X-SGIP-Usuario']).toBeUndefined()
  })

  it('con sesión manda X-SGIP-Usuario, nunca Authorization, y pide la cookie de la misma origen', async () => {
    guardarSesion({ usuarioId: 7, nombre: 'Ana' })
    responder(200, [])
    await api.catalogoPagina()
    const [, opciones] = global.fetch.mock.calls[0]
    expect(opciones.headers['X-SGIP-Usuario']).toBe('7')
    expect(opciones.headers.Authorization).toBeUndefined()
    expect(opciones.credentials).toBe('same-origin')
  })

  it('una sesión sin usuarioId no manda X-SGIP-Usuario', async () => {
    guardarSesion({ nombre: 'Ana' })
    responder(200, [])
    await api.catalogoPagina()
    expect(global.fetch.mock.calls[0][1].headers['X-SGIP-Usuario']).toBeUndefined()
  })

  it('el usuarioId 0 también se manda: solo null o ausente lo omite', async () => {
    guardarSesion({ usuarioId: 0 })
    responder(200, [])
    await api.catalogoPagina()
    expect(global.fetch.mock.calls[0][1].headers['X-SGIP-Usuario']).toBe('0')
  })

  it('un 401 cierra la sesión local', async () => {
    guardarSesion({ usuarioId: 7, nombre: 'Ana' })
    responder(401, {})
    await expect(api.catalogoPagina()).rejects.toBeInstanceOf(ErrorApi)
    expect(haySesion()).toBe(false)
  })

  it('un 401 del login muestra el detalle del backend y no habla de sesión', async () => {
    responder(401, { detail: 'El correo o la contraseña no son correctos.' })
    await expect(api.entrar('a@b.co', 'x')).rejects.toThrow('El correo o la contraseña no son correctos.')
  })

  it('el ingreso no manda el token de una sesión que la pestaña aún guarde', async () => {
    // Con el cambio de contraseña pendiente, el servidor respondería 403 a
    // un ingreso que llegue con ese token: la ruta es pública y debe serlo
    // también para quien conserva una sesión restringida.
    guardarSesion({ usuarioId: 7, nombre: 'Ana', debeCambiarClave: true })
    responder(200, { token: 'nuevo' })

    await api.entrar('a@b.co', 'x')

    const [, opciones] = global.fetch.mock.calls[0]
    expect(opciones.headers['X-SGIP-Usuario']).toBeUndefined()
  })

  it('un 401 del login no borra una sesión que ya exista', async () => {
    // Un intento fallido de entrar no debe echar a quien ya tenía una
    // sesión abierta en la pestaña.
    guardarSesion({ usuarioId: 7, nombre: 'Ana' })
    responder(401, { detail: 'x' })
    await expect(api.entrar('a@b.co', 'x')).rejects.toBeInstanceOf(ErrorApi)
    expect(haySesion()).toBe(true)
  })

  it('pedir el código de recuperación no manda el token de una sesión guardada', async () => {
    guardarSesion({ usuarioId: 7, nombre: 'Ana', debeCambiarClave: true })
    responder(200, { mensaje: 'x' })
    await api.pedirCodigoRecuperacion('a@b.co')
    const [ruta, opciones] = global.fetch.mock.calls[0]
    expect(ruta).toBe('/api/v1/auth/recuperacion')
    expect(opciones.headers['X-SGIP-Usuario']).toBeUndefined()
    expect(JSON.parse(opciones.body)).toEqual({ correo: 'a@b.co' })
  })

  it('confirmar la recuperación manda correo, código y clave nueva, sin token', async () => {
    guardarSesion({ usuarioId: 7, nombre: 'Ana' })
    responder(200, { mensaje: 'Listo.' })
    await api.confirmarRecuperacion({ correo: 'a@b.co', codigo: '123456', nueva: 'clave-nueva-1' })
    const [ruta, opciones] = global.fetch.mock.calls[0]
    expect(ruta).toBe('/api/v1/auth/recuperacion/confirmar')
    expect(opciones.headers['X-SGIP-Usuario']).toBeUndefined()
    expect(JSON.parse(opciones.body)).toEqual({ correo: 'a@b.co', codigo: '123456', nueva: 'clave-nueva-1' })
  })

  it('un 401 al confirmar la recuperación no borra la sesión', async () => {
    guardarSesion({ usuarioId: 7, nombre: 'Ana' })
    responder(401, { detail: 'x' })
    await expect(api.confirmarRecuperacion({ correo: 'a@b.co', codigo: '1', nueva: 'x' }))
      .rejects.toBeInstanceOf(ErrorApi)
    expect(haySesion()).toBe(true)
  })

  it('un 400 al confirmar trae el detail del servidor y no toca la sesión', async () => {
    guardarSesion({ usuarioId: 7, nombre: 'Ana' })
    responder(400, { detail: 'El código no es válido o ya venció. Pide uno nuevo.' })
    await expect(api.confirmarRecuperacion({ correo: 'a@b.co', codigo: '1', nueva: 'x' }))
      .rejects.toThrow('El código no es válido o ya venció. Pide uno nuevo.')
    expect(haySesion()).toBe(true)
  })

  it('registrarse manda los datos tal cual y no lleva la cabecera de una sesión guardada', async () => {
    guardarSesion({ usuarioId: 7, nombre: 'Ana', debeCambiarClave: true })
    responder(201, { token: 'nuevo', usuarioId: 31 })
    const datos = { razonSocial: 'Tienda Ana', correo: 'ana@tienda.co', ciudad: null }
    await expect(api.registrar(datos)).resolves.toEqual({ token: 'nuevo', usuarioId: 31 })
    const [ruta, opciones] = global.fetch.mock.calls[0]
    expect(ruta).toBe('/api/v1/auth/registro')
    expect(opciones.method).toBe('POST')
    expect(opciones.headers['X-SGIP-Usuario']).toBeUndefined()
    expect(JSON.parse(opciones.body)).toEqual(datos)
  })

  it('un registro rechazado trae el tipo del problema y no borra la sesión que haya', async () => {
    guardarSesion({ usuarioId: 7, nombre: 'Ana' })
    responder(401, { detail: 'x', type: 'urn:sgip:lo-que-sea' })
    await expect(api.registrar({})).rejects.toMatchObject({ estado: 401, tipo: 'urn:sgip:lo-que-sea' })
    expect(haySesion()).toBe(true)
  })

  describe('la entrada con Google', () => {
    it('pide el ID de cliente por GET, sin la cabecera de una sesión guardada', async () => {
      guardarSesion({ usuarioId: 7, nombre: 'Ana' })
      responder(200, { clienteId: 'id-de-prueba' })
      await expect(api.configuracionGoogle()).resolves.toEqual({ clienteId: 'id-de-prueba' })
      const [ruta, opciones] = global.fetch.mock.calls[0]
      expect(ruta).toBe('/api/v1/auth/google')
      expect(opciones.method).toBeUndefined()
      expect(opciones.headers['X-SGIP-Usuario']).toBeUndefined()
    })

    it('entrar con Google manda solo la credencial', async () => {
      responder(200, { usuarioId: 31, rol: 'ADMINISTRADOR' })
      await api.entrarConGoogle('cred-prueba')
      const [ruta, opciones] = global.fetch.mock.calls[0]
      expect(ruta).toBe('/api/v1/auth/google/ingreso')
      expect(opciones.method).toBe('POST')
      expect(JSON.parse(opciones.body)).toEqual({ credencial: 'cred-prueba' })
    })

    it('un 401 de /auth/google/ingreso con una sesión guardada no la borra, no manda X-SGIP-Usuario ni habla de sesión', async () => {
      guardarSesion({ usuarioId: 7, nombre: 'Ana' })
      responder(401, { detail: 'No pudimos confirmar tu cuenta de Google. Vuelve a intentarlo.', codigo: 'CREDENCIAL_GOOGLE' })
      const error = await api.entrarConGoogle('cred-prueba').catch((e) => e)
      expect(error).toBeInstanceOf(ErrorApi)
      expect(error).toMatchObject({ estado: 401, codigo: 'CREDENCIAL_GOOGLE' })
      expect(error.message).toBe('No pudimos confirmar tu cuenta de Google. Vuelve a intentarlo.')
      expect(global.fetch.mock.calls[0][1].headers['X-SGIP-Usuario']).toBeUndefined()
      expect(haySesion()).toBe(true)
    })

    it('el ErrorApi trae el cuerpo completo: el 404 SIN_CUENTA conserva el correo y el nombre', async () => {
      responder(404, { detail: 'Aún no tienes un negocio creado con esta cuenta de Google.', codigo: 'SIN_CUENTA', correo: 'ana@gmail.com', nombre: 'Ana Ruiz' })
      const error = await api.entrarConGoogle('cred-prueba').catch((e) => e)
      expect(error).toMatchObject({ estado: 404, codigo: 'SIN_CUENTA' })
      expect(error.cuerpo.correo).toBe('ana@gmail.com')
      expect(error.cuerpo.nombre).toBe('Ana Ruiz')
    })

    it('registrarse con Google va a su ruta, sin la cabecera de sesión, y un 401 no borra la sesión', async () => {
      guardarSesion({ usuarioId: 7, nombre: 'Ana' })
      responder(401, { detail: 'x', codigo: 'CREDENCIAL_GOOGLE' })
      const datos = { credencial: 'cred-prueba', razonSocial: 'Tienda Ana' }
      await expect(api.registrarConGoogle(datos)).rejects.toMatchObject({ estado: 401 })
      const [ruta, opciones] = global.fetch.mock.calls[0]
      expect(ruta).toBe('/api/v1/auth/registro/google')
      expect(opciones.method).toBe('POST')
      expect(opciones.headers['X-SGIP-Usuario']).toBeUndefined()
      expect(JSON.parse(opciones.body)).toEqual(datos)
      expect(haySesion()).toBe(true)
    })

    it('una respuesta de error sin cuerpo JSON deja `cuerpo` vacío', async () => {
      global.fetch.mockResolvedValue({ ok: false, status: 500, json: async () => { throw new Error('sin cuerpo') } })
      const error = await api.entrarConGoogle('x').catch((e) => e)
      expect(error.cuerpo).toBeUndefined()
      expect(error.message).toBe('No se pudo completar la operación.')
    })
  })

  it('una ruta parecida a las públicas, pero que no lo es, sí lleva el token', async () => {
    guardarSesion({ usuarioId: 7, nombre: 'Ana' })
    responder(200, {})
    await api.pedirCodigoRecuperacion('a@b.co')
    const { pedir } = await import('./api.js')
    await pedir('/auth/recuperacion/otra', { method: 'POST', body: {} })
    const [, opciones] = global.fetch.mock.calls[1]
    expect(opciones.headers['X-SGIP-Usuario']).toBe('7')
  })

  it('cambiar la clave manda las dos contraseñas y acepta el 204', async () => {
    guardarSesion({ usuarioId: 7, nombre: 'Ana' })
    global.fetch.mockResolvedValue({ ok: true, status: 204, json: async () => { throw new Error('sin cuerpo') } })

    await expect(api.cambiarClave('actual-1', 'nueva-1234')).resolves.toBeNull()

    const [ruta, opciones] = global.fetch.mock.calls[0]
    expect(ruta).toBe('/api/v1/auth/clave')
    expect(opciones.method).toBe('POST')
    expect(JSON.parse(opciones.body)).toEqual({ claveActual: 'actual-1', claveNueva: 'nueva-1234' })
  })

  it('un 400 al cambiar la clave no se toma por sesión expirada', async () => {
    // Por eso el backend responde 400 y no 401 cuando la actual está mal:
    // un 401 cerraría la sesión del usuario por un error de tecleo.
    guardarSesion({ usuarioId: 7, nombre: 'Ana' })
    responder(400, { detail: 'La contraseña actual no es correcta.' })

    await expect(api.cambiarClave('mala', 'nueva-1234'))
      .rejects.toThrow('La contraseña actual no es correcta.')
    expect(haySesion()).toBe(true)
  })

  it('el error lleva el tipo del problema para distinguir un 409 de otro', async () => {
    responder(409, { type: 'urn:sgip:producto-cambio', detail: 'Cambió.' })
    const e = await api.editarProducto(1, {}).catch((x) => x)
    expect(e).toBeInstanceOf(ErrorApi)
    expect(e.estado).toBe(409)
    expect(e.tipo).toBe('urn:sgip:producto-cambio')
  })

  it('el error lleva también el título del problema', async () => {
    responder(409, { type: 'urn:sgip:caja:clave-en-uso', title: 'Clave en uso', detail: 'x' })
    const e = await api.editarProducto(1, {}).catch((x) => x)
    expect(e.titulo).toBe('Clave en uso')
    expect(e.tipo).toBe('urn:sgip:caja:clave-en-uso')
  })

  it('usa el detalle del ProblemDetail como mensaje', async () => {
    responder(409, { detail: 'Ya existe una categoría llamada «Bebidas».' })
    await expect(api.categorias()).rejects.toThrow('Ya existe una categoría llamada «Bebidas».')
  })

  it('un error sin cuerpo JSON no rompe la aplicación', async () => {
    global.fetch.mockResolvedValue({
      ok: false, status: 500, json: async () => { throw new Error('sin cuerpo') },
    })
    await expect(api.categorias()).rejects.toThrow('No se pudo completar la operación.')
  })

  it('el texto de búsqueda se codifica antes de ponerlo en la ruta', async () => {
    responder(200, [])
    await api.catalogoPagina({ busqueda: 'arroz & panela' })
    const [ruta] = global.fetch.mock.calls[0]
    expect(ruta).toBe('/api/v1/productos/lista?busqueda=arroz%20%26%20panela')
  })

  it('los filtros vacíos no viajan en la consulta', async () => {
    responder(200, [])
    // Mandar «categoria=» no es lo mismo que no mandarla: el backend
    // recibiría una cadena en vez de nulo y el filtro dejaría de
    // anularse a sí mismo.
    await api.catalogoPagina({ busqueda: '', categoria: '', proveedor: null, estado: undefined })
    const [ruta] = global.fetch.mock.calls[0]
    expect(ruta).toBe('/api/v1/productos/lista')
  })

  it('los filtros que sí tienen valor se combinan', async () => {
    responder(200, [])
    await api.catalogoPagina({ busqueda: 'arroz', categoria: 4, proveedor: 9, estado: 'AGOTADO' })
    const [ruta] = global.fetch.mock.calls[0]
    expect(ruta).toBe('/api/v1/productos/lista?busqueda=arroz&categoria=4&proveedor=9&estado=AGOTADO')
  })

  it('sin argumentos pide la lista del servidor sin filtros ni página', async () => {
    responder(200, [])
    await api.catalogoPagina()
    const [ruta] = global.fetch.mock.calls[0]
    expect(ruta).toBe('/api/v1/productos/lista')
  })

  it('la página viaja con los filtros, también la 0', async () => {
    responder(200, {})
    await api.catalogoPagina({ estado: 'CRITICO', pagina: 3 })
    await api.catalogoPagina({ pagina: 0 })
    expect(global.fetch.mock.calls[0][0]).toBe('/api/v1/productos/lista?estado=CRITICO&pagina=3')
    expect(global.fetch.mock.calls[1][0]).toBe('/api/v1/productos/lista?pagina=0')
  })

  it('editar un producto va por PUT con el cuerpo en JSON', async () => {
    responder(200, {})
    await api.editarProducto(11, { nombre: 'Arroz', costo: 3400 })
    const [ruta, opciones] = global.fetch.mock.calls[0]
    expect(ruta).toBe('/api/v1/productos/11')
    expect(opciones.method).toBe('PUT')
    expect(opciones.headers['Content-Type']).toBe('application/json')
    expect(JSON.parse(opciones.body).nombre).toBe('Arroz')
  })

  it('desactivar una categoría es un POST, no un DELETE', async () => {
    responder(200, {})
    // Nada se borra: los productos que la usaron conservan su historial.
    await api.desactivarCategoria(8)
    const [ruta, opciones] = global.fetch.mock.calls[0]
    expect(ruta).toBe('/api/v1/categorias/8/desactivar')
    expect(opciones.method).toBe('POST')
  })

  it('renombrar una categoría va por PUT', async () => {
    responder(200, {})
    await api.editarCategoria(8, { nombre: 'Granos', descripcion: null })
    const [ruta, opciones] = global.fetch.mock.calls[0]
    expect(ruta).toBe('/api/v1/categorias/8')
    expect(opciones.method).toBe('PUT')
  })

  it('la subida no fija Content-Type', async () => {
    // Con FormData lo pone el navegador, y tiene que incluir el boundary
    // que separa las partes. Escribirlo a mano rompe la peticion y el
    // servidor responde que no llego ningun archivo.
    guardarSesion({ usuarioId: 7, nombre: 'Ana' })
    responder(200, { id: 1 })
    await api.subirLogo(new File(['x'], 'logo.png', { type: 'image/png' }))

    const [, opciones] = global.fetch.mock.calls[0]
    expect(opciones.headers['Content-Type']).toBeUndefined()
    expect(opciones.headers['X-SGIP-Usuario']).toBe('7')
    expect(opciones.headers.Authorization).toBeUndefined()
    expect(opciones.credentials).toBe('same-origin')
    expect(opciones.body).toBeInstanceOf(FormData)
  })

  it('subir el logo con éxito vacía el logo en memoria; si falla, lo conserva', async () => {
    vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => {})
    guardarLogo({ usuarioId: 1, promesa: Promise.resolve('blob:a'), url: 'blob:a' })
    responder(400, { detail: 'x' })
    await expect(api.subirLogo(new File(['x'], 'a.png'))).rejects.toThrow()
    expect(estadoDelLogo().url).toBe('blob:a')
    responder(200, {})
    await api.subirLogo(new File(['x'], 'a.png'))
    expect(estadoDelLogo()).toMatchObject({ promesa: null, url: null })
  })

  it('la subida manda el archivo bajo el nombre que espera el backend', async () => {
    responder(200, {})
    const archivo = new File(['x'], 'foto.jpg', { type: 'image/jpeg' })
    await api.subirImagen(11, archivo)

    const [ruta, opciones] = global.fetch.mock.calls[0]
    expect(ruta).toBe('/api/v1/productos/11/imagenes')
    expect(opciones.body.get('archivo')).toBe(archivo)
  })

  it('un error de subida muestra el detalle del backend', async () => {
    responder(400, { detail: 'Solo se admiten imagenes JPEG, PNG o WebP.' })
    await expect(api.subirLogo(new File(['x'], 'a.txt'))).rejects
      .toThrow('Solo se admiten imagenes JPEG, PNG o WebP.')
  })

  it('un 401 en la subida tambien cierra la sesion', async () => {
    guardarSesion({ usuarioId: 7, nombre: 'Ana' })
    responder(401, {})
    await expect(api.subirLogo(new File(['x'], 'a.png'))).rejects.toBeInstanceOf(ErrorApi)
    expect(haySesion()).toBe(false)
  })

  it('un 204 no intenta leer cuerpo', async () => {
    guardarSesion({ usuarioId: 7, nombre: 'Ana' })
    global.fetch.mockResolvedValue({ ok: true, status: 204 })
    await expect(api.salir()).resolves.toBeNull()
  })
})

describe('imágenes protegidas', () => {
  beforeEach(() => {
    sessionStorage.clear()
    global.fetch = vi.fn()
    global.URL.createObjectURL = vi.fn(() => 'blob:falsa')
  })
  afterEach(() => { vi.restoreAllMocks() })

  it('pide la imagen con la cabecera de autorización', async () => {
    // Una etiqueta <img> no la manda, y por eso el backend la rechazaba.
    guardarSesion({ usuarioId: 7, nombre: 'Ana' })
    global.fetch.mockResolvedValue({ ok: true, status: 200, blob: async () => new Blob(['x']) })

    const url = await imagenAutenticada('/api/v1/productos/6/imagen')

    const [ruta, opciones] = global.fetch.mock.calls[0]
    expect(ruta).toBe('/api/v1/productos/6/imagen')
    expect(opciones.headers['X-SGIP-Usuario']).toBe('7')
    expect(opciones.headers.Authorization).toBeUndefined()
    expect(opciones.credentials).toBe('same-origin')
    expect(url).toBe('blob:falsa')
  })

  it('un 401 al cargar una imagen NO cierra la sesion', async () => {
    // Echar al usuario por una miniatura rota es peor que la miniatura
    // rota. La sesion la gobiernan las llamadas de datos, no las imagenes.
    guardarSesion({ usuarioId: 7, nombre: 'Ana' })
    global.fetch.mockResolvedValue({ ok: false, status: 401 })

    await expect(imagenAutenticada('/api/v1/empresa/logo')).rejects.toBeInstanceOf(ErrorApi)
    expect(haySesion()).toBe(true)
  })

  it('una imagen que el servidor niega lanza error en vez de devolver una URL rota', async () => {
    global.fetch.mockResolvedValue({ ok: false, status: 401 })

    await expect(imagenAutenticada('/api/v1/productos/6/imagen')).rejects.toBeInstanceOf(ErrorApi)
    expect(global.URL.createObjectURL).not.toHaveBeenCalled()
  })
})

describe('PIN de autorización', () => {
  it('lee si ya está configurado y lo fija con el actual solo cuando lo hay', async () => {
    guardarSesion({ usuarioId: 7, nombre: 'Ana' })
    global.fetch.mockResolvedValue({ ok: true, status: 200, json: async () => ({ configurado: true }) })
    await expect(api.estadoPin()).resolves.toEqual({ configurado: true })
    expect(global.fetch.mock.calls[0][0]).toBe('/api/v1/perfil/pin')

    global.fetch.mockResolvedValue({ ok: true, status: 204, json: async () => { throw new Error('sin cuerpo') } })
    await api.fijarPin('1111', '4821')
    const [ruta, opciones] = global.fetch.mock.calls[1]
    expect(ruta).toBe('/api/v1/perfil/pin')
    expect(opciones.method).toBe('PUT')
    expect(JSON.parse(opciones.body)).toEqual({ pinActual: '1111', pinNuevo: '4821' })

    await api.fijarPin(null, '4821')
    expect(JSON.parse(global.fetch.mock.calls[2][1].body)).toEqual({ pinActual: null, pinNuevo: '4821' })
  })
})

describe('pedir exportado', () => {
  it('se exporta para que cada sección arme su módulo sin tocar api.js', async () => {
    const { pedir } = await import('./api.js')
    expect(typeof pedir).toBe('function')
  })
})

describe('descarga de la plantilla de precios', () => {
  beforeEach(() => {
    sessionStorage.clear()
    global.fetch = vi.fn()
    global.URL.createObjectURL = vi.fn(() => 'blob:plantilla')
    global.URL.revokeObjectURL = vi.fn()
  })
  afterEach(() => { vi.restoreAllMocks() })

  function conBinario(nombreEnCabecera) {
    global.fetch.mockResolvedValue({
      ok: true, status: 200,
      headers: { get: (n) => (n.toLowerCase() === 'content-disposition' ? nombreEnCabecera : null) },
      blob: async () => new Blob(['x']),
    })
    const enlaces = []
    const crear = document.createElement.bind(document)
    vi.spyOn(document, 'createElement').mockImplementation((etiqueta) => {
      const el = crear(etiqueta)
      if (etiqueta === 'a') { el.click = vi.fn(); enlaces.push(el) }
      return el
    })
    return enlaces
  }

  it('laDescargaPideLaRutaConElProveedorYUsaElNombreDelServidor', async () => {
    guardarSesion({ usuarioId: 7, nombre: 'Ana' })
    const enlaces = conBinario('attachment; filename="plantilla-precios-mayorista-tech.xlsx"')

    await api.descargarPlantilla(7)

    const [ruta, opciones] = global.fetch.mock.calls[0]
    expect(ruta).toBe('/api/v1/importaciones/plantilla?proveedorId=7')
    expect(opciones.headers['X-SGIP-Usuario']).toBe('7')
    expect(opciones.headers.Authorization).toBeUndefined()
    expect(opciones.credentials).toBe('same-origin')
    expect(enlaces).toHaveLength(1)
    expect(enlaces[0].download).toBe('plantilla-precios-mayorista-tech.xlsx')
    expect(enlaces[0].click).toHaveBeenCalledTimes(1)
    // Se libera después del clic: en Safari y navegadores viejos, revocar de inmediato corta la descarga.
    expect(global.URL.revokeObjectURL).not.toHaveBeenCalled()
    await vi.waitFor(() => expect(global.URL.revokeObjectURL).toHaveBeenCalledWith('blob:plantilla'))
  })

  it('acepta el nombre sin comillas', async () => {
    const enlaces = conBinario('attachment; filename=plantilla.xlsx')
    await api.descargarPlantilla(7)
    expect(enlaces[0].download).toBe('plantilla.xlsx')
  })

  it('un filename* mal codificado no lanza y la descarga sigue', async () => {
    const enlaces = conBinario("attachment; filename*=UTF-8''%E0%A4%A")
    await expect(api.descargarPlantilla(7)).resolves.toBeUndefined()
    expect(enlaces[0].click).toHaveBeenCalledTimes(1)
    expect(enlaces[0].download).toMatch(/\.xlsx$|%E0%A4%A$/)
    expect(enlaces[0].download).not.toBe('')
  })

  it('un 500 con JSON sin detail da el mensaje genérico', async () => {
    global.fetch.mockResolvedValue({ ok: false, status: 500, json: async () => ({ title: 'Error' }) })
    await expect(api.descargarPlantilla(7)).rejects.toMatchObject({
      estado: 500, message: 'No se pudo descargar la plantilla.' })
  })

  it('sin Content-Disposition usa el nombre de respaldo', async () => {
    const enlaces = conBinario(null)
    await api.descargarPlantilla(7)
    expect(enlaces[0].download).toBe('plantilla-precios.xlsx')
  })

  it('un error trae el detalle del servidor y un 401 no cierra la sesión', async () => {
    guardarSesion({ usuarioId: 7, nombre: 'Ana' })
    global.fetch.mockResolvedValue({
      ok: false, status: 404, json: async () => ({ detail: 'El proveedor no existe.' }),
    })
    await expect(api.descargarPlantilla(7)).rejects.toMatchObject({ estado: 404, message: 'El proveedor no existe.' })

    global.fetch.mockResolvedValue({ ok: false, status: 401, json: async () => { throw new Error('sin cuerpo') } })
    await expect(api.descargarPlantilla(7)).rejects.toMatchObject({ message: 'No se pudo descargar la plantilla.' })
    expect(haySesion()).toBe(true)
    expect(global.URL.createObjectURL).not.toHaveBeenCalled()
  })
})

describe('cotizaciones', () => {
  beforeEach(() => {
    sessionStorage.clear()
    global.fetch = vi.fn()
    global.URL.createObjectURL = vi.fn(() => 'blob:cotizacion')
    global.URL.revokeObjectURL = vi.fn()
  })
  afterEach(() => { vi.restoreAllMocks() })

  const responder = (cuerpo, estado = 200) => global.fetch.mockResolvedValue({ ok: true, status: estado, json: async () => cuerpo })

  it('cotizacionesPideLaListaSoloConLoQueSeEligio', async () => {
    responder({ elementos: [], pagina: 0, tamano: 20, total: 0 })
    await api.cotizaciones({ estado: 'VIGENTE', q: 'ruiz', pagina: 2 })
    expect(global.fetch.mock.calls[0][0]).toBe('/api/v1/cotizaciones?estado=VIGENTE&q=ruiz&pagina=2')
    await api.cotizaciones({ estado: '', q: '' })
    expect(global.fetch.mock.calls[1][0]).toBe('/api/v1/cotizaciones')
  })

  it('cotizacionYPorNumeroPidenElDetalle', async () => {
    responder({ id: 5 })
    await api.cotizacion(5)
    await api.cotizacionPorNumero('COT-00000012')
    expect(global.fetch.mock.calls[0][0]).toBe('/api/v1/cotizaciones/5')
    expect(global.fetch.mock.calls[1][0]).toBe('/api/v1/cotizaciones/numero/COT-00000012')
  })

  it('crearCotizacionManda201SinPrecios', async () => {
    responder({ id: 5 }, 201)
    await api.crearCotizacion({ clienteId: null, lineas: [{ productoId: 3, cantidad: 2 }], observaciones: null })
    const [ruta, opciones] = global.fetch.mock.calls[0]
    expect(ruta).toBe('/api/v1/cotizaciones')
    expect(opciones.method).toBe('POST')
    expect(JSON.parse(opciones.body)).toEqual({ clienteId: null, lineas: [{ productoId: 3, cantidad: 2 }], observaciones: null })
  })

  it('anularCotizacionMandaElMotivo', async () => {
    responder({ id: 5 })
    await api.anularCotizacion(5, 'Se equivocó el cliente')
    const [ruta, opciones] = global.fetch.mock.calls[0]
    expect(ruta).toBe('/api/v1/cotizaciones/5/anulacion')
    expect(opciones.method).toBe('POST')
    expect(JSON.parse(opciones.body)).toEqual({ motivo: 'Se equivocó el cliente' })
  })

  it('descargarCotizacionPdfUsaElNombreDelServidorYElRespaldo', async () => {
    guardarSesion({ usuarioId: 7, nombre: 'Ana' })
    const enlaces = []
    const crear = document.createElement.bind(document)
    vi.spyOn(document, 'createElement').mockImplementation((etiqueta) => {
      const el = crear(etiqueta)
      if (etiqueta === 'a') { el.click = vi.fn(); enlaces.push(el) }
      return el
    })
    const conCabecera = (valor) => global.fetch.mockResolvedValue({
      ok: true, status: 200,
      headers: { get: (n) => (n.toLowerCase() === 'content-disposition' ? valor : null) },
      blob: async () => new Blob(['x']),
    })
    conCabecera('attachment; filename="cotizacion-COT-00000012.pdf"')
    await api.descargarCotizacionPdf(5)
    expect(global.fetch.mock.calls[0][0]).toBe('/api/v1/cotizaciones/5/pdf')
    expect(global.fetch.mock.calls[0][1].headers['X-SGIP-Usuario']).toBe('7')
    expect(enlaces[0].download).toBe('cotizacion-COT-00000012.pdf')
    conCabecera(null)
    await api.descargarCotizacionPdf(5)
    expect(enlaces[1].download).toBe('cotizacion.pdf')
  })

  it('descargarCotizacionPdfFallaConUnMensajeSiElServidorNoDiceNada', async () => {
    global.fetch.mockResolvedValue({ ok: false, status: 500, json: async () => ({}) })
    await expect(api.descargarCotizacionPdf(5)).rejects.toMatchObject({
      estado: 500, message: 'No se pudo descargar la cotización.' })
  })
})

describe('informes', () => {
  beforeEach(() => {
    sessionStorage.clear()
    global.fetch = vi.fn()
    global.URL.createObjectURL = vi.fn(() => 'blob:informe')
    global.URL.revokeObjectURL = vi.fn()
  })
  afterEach(() => { vi.restoreAllMocks() })

  it('informe pide la ruta con los filtros y descarta los vacíos', async () => {
    guardarSesion({ usuarioId: 7, nombre: 'Ana' })
    global.fetch.mockResolvedValue({ ok: true, status: 200, json: async () => ({ filas: [] }) })
    await api.informe('ventas-netas', { desde: '2026-11-01', hasta: '', agrupar: undefined, pagina: 0 })
    const [ruta, opciones] = global.fetch.mock.calls[0]
    expect(ruta).toBe('/api/v1/informes/ventas-netas?desde=2026-11-01&pagina=0')
    expect(opciones.headers['X-SGIP-Usuario']).toBe('7')
  })

  it('un 400 de un informe trae el detalle tal cual', async () => {
    global.fetch.mockResolvedValue({
      ok: false, status: 400, json: async () => ({ detail: 'Elige un período de máximo un año.' }),
    })
    await expect(api.informe('sin-movimiento', {})).rejects.toMatchObject({
      estado: 400, message: 'Elige un período de máximo un año.' })
  })

  it('descargarInforme usa la ruta /excel, el nombre del servidor y el respaldo informe.xlsx', async () => {
    const enlaces = []
    const crear = document.createElement.bind(document)
    vi.spyOn(document, 'createElement').mockImplementation((etiqueta) => {
      const el = crear(etiqueta)
      if (etiqueta === 'a') { el.click = vi.fn(); enlaces.push(el) }
      return el
    })
    const respuesta = (cabecera) => ({
      ok: true, status: 200, headers: { get: () => cabecera }, blob: async () => new Blob(['x']),
    })
    global.fetch.mockResolvedValueOnce(respuesta('attachment; filename="informe-ventas-netas.xlsx"'))
    await api.descargarInforme('ventas-netas', { desde: '2026-11-01', agrupar: 'vendedor' })
    expect(global.fetch.mock.calls[0][0])
      .toBe('/api/v1/informes/ventas-netas/excel?desde=2026-11-01&agrupar=vendedor')
    expect(enlaces[0].download).toBe('informe-ventas-netas.xlsx')

    global.fetch.mockResolvedValueOnce(respuesta(null))
    await api.descargarInforme('pendientes-reposicion')
    expect(enlaces[1].download).toBe('informe.xlsx')
  })

  it('descargarInforme que falla sin cuerpo dice «No se pudo descargar el informe.»', async () => {
    global.fetch.mockResolvedValue({ ok: false, status: 500, json: async () => { throw new Error('sin cuerpo') } })
    await expect(api.descargarInforme('sin-movimiento')).rejects.toMatchObject({
      estado: 500, message: 'No se pudo descargar el informe.' })
  })
})
