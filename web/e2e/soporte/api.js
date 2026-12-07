import { CUENTAS } from './cuentas.js'

/**
 * Atajos al backend (por el proxy de la web, el mismo camino del navegador)
 * para PREPARAR datos. Lo que se prueba se hace en pantalla; esto solo deja el
 * escenario listo sin depender de otra prueba ni de los datos de la muestra.
 */
export class Api {
  constructor(request, token) {
    this.request = request
    this.token = token
  }

  static async entrar(request, correo, clave) {
    const r = await request.post('/api/v1/auth/login', { data: { correo, clave } })
    if (!r.ok()) throw new Error(`No pudo entrar ${correo}: ${r.status()} ${await r.text()}`)
    return r.json()
  }

  static async comoAdministrador(request) {
    const sesion = await Api.entrar(request, CUENTAS.administrador.correo, CUENTAS.administrador.clave)
    return new Api(request, sesion.token)
  }

  async pedir(metodo, ruta, data, { esperado } = {}) {
    const r = await this.request.fetch(`/api/v1${ruta}`, {
      method: metodo,
      data,
      headers: this.token ? { Authorization: `Bearer ${this.token}` } : {},
    })
    if (esperado !== undefined ? r.status() !== esperado : !r.ok()) {
      throw new Error(`${metodo} ${ruta} respondió ${r.status()}: ${await r.text()}`)
    }
    return r.status() === 204 ? null : r.json()
  }

  get(ruta) { return this.pedir('GET', ruta) }
  post(ruta, data) { return this.pedir('POST', ruta, data) }
  put(ruta, data) { return this.pedir('PUT', ruta, data) }

  /**
   * Un usuario propio de la prueba, ya con su contraseña definitiva (el alta
   * deja el cambio pendiente). Devuelve la sesión lista para la pantalla.
   */
  async crearUsuario(prefijo, rol = 'VENDEDOR', { pin } = {}) {
    const correo = `${prefijo.toLowerCase()}-${rol.slice(0, 3).toLowerCase()}@e2e.prueba.co`
    const inicial = `Inicial-${prefijo}-1a`
    const clave = `Definitiva-${prefijo}-2b`
    const usuario = await this.post('/usuarios', { nombre: `${rol === 'VENDEDOR' ? 'Vendedor' : 'Admin'} ${prefijo}`, correo, clave: inicial, rol })
    const primera = await Api.entrar(this.request, correo, inicial)
    await new Api(this.request, primera.token).post('/auth/clave', { claveActual: inicial, claveNueva: clave })
    const sesion = await Api.entrar(this.request, correo, clave)
    if (pin) await new Api(this.request, sesion.token).put('/perfil/pin', { pinActual: null, pinNuevo: pin })
    return { ...usuario, correo, clave, sesion, api: new Api(this.request, sesion.token) }
  }

  /**
   * La fila de ventas netas (agrupadas por vendedor) de un vendedor, recorriendo todas las páginas:
   * la lista crece con cada corrida y una sola página podría dejarlo fuera. Null si no vendió nada.
   */
  async ventasNetasDe(nombre) {
    let vistas = 0
    for (let pagina = 0; pagina < 1000; pagina += 1) {
      const informe = await this.get(`/informes/ventas-netas?agrupar=vendedor&tamano=100&pagina=${pagina}`)
      const fila = informe.filas.find((f) => f.nombre === nombre)
      if (fila) return fila
      vistas += informe.filas.length
      if (informe.filas.length === 0 || vistas >= informe.totalFilas) return null
    }
    throw new Error('Demasiadas páginas de ventas netas')
  }

  crearCategoria(prefijo) {
    return this.post('/categorias', { nombre: `Cat ${prefijo}`, descripcion: 'Creada por el recorrido e2e' })
  }

  crearProveedor(prefijo) {
    const nit = String(900000000 + Math.floor(Math.random() * 99999999))
    return this.post('/proveedores', {
      razonSocial: `Proveedor ${prefijo} SAS`, nit, contacto: 'Contacto e2e', correo: 'compras@e2e.prueba.co',
      telefono: '3001234567', plazoDias: 30,
    })
  }

  /**
   * Da de alta un producto. Reintenta el 409 «Otra persona estaba guardando al mismo tiempo»: dos altas
   * simultáneas de productos distintos chocan en la base (H-4) y aquí solo se prepara el escenario.
   */
  async crearProducto({ categoriaId, proveedorId, codigo, nombre, costo = 10000, existencia = 20, existenciaMinima = 2, porcentaje = 20 }) {
    const datos = { categoriaId, proveedorId, codigo, nombre, costo, existencia, existenciaMinima, contado: { porcentaje } }
    for (let intento = 1; ; intento += 1) {
      try {
        return await this.post('/productos', datos)
      } catch (error) {
        if (intento >= 5 || !/ respondió 409: .*al mismo tiempo/.test(error.message)) throw error
        await new Promise((listo) => setTimeout(listo, 200 * intento))
      }
    }
  }

  /** El primer proveedor de la muestra: para no llenar la lista de proveedores con uno por prueba. */
  async proveedorDeLaMuestra() {
    const lista = await this.get('/proveedores')
    return lista.find((p) => !/^Proveedor E/.test(p.razonSocial)) ?? lista[0]
  }

  /**
   * Una categoría propia con `cuantos` productos de costos distintos. El proveedor es
   * el de la muestra, salvo que se pida uno propio (`proveedorPropio`).
   */
  async surtido(prefijo, cuantos = 3, { existencia = 20, existenciaMinima = 2, proveedorPropio = false } = {}) {
    const categoria = await this.crearCategoria(prefijo)
    const proveedor = proveedorPropio ? await this.crearProveedor(prefijo) : await this.proveedorDeLaMuestra()
    const productos = []
    for (let i = 1; i <= cuantos; i += 1) {
      productos.push(await this.crearProducto({
        categoriaId: categoria.id, proveedorId: proveedor.id, codigo: `${prefijo}-${i}`,
        nombre: `Articulo ${prefijo} ${i}`, costo: 10000 * i, existencia, existenciaMinima,
      }))
    }
    return { categoria, proveedor, productos }
  }
}
