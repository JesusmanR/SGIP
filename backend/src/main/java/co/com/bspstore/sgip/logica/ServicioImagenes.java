package co.com.bspstore.sgip.logica;

import co.com.bspstore.sgip.config.ContextoEmpresa;
import co.com.bspstore.sgip.datos.EmpresaRepositorio;
import co.com.bspstore.sgip.datos.ProductoImagenRepositorio;
import co.com.bspstore.sgip.datos.ProductoRepositorio;
import co.com.bspstore.sgip.modelo.Empresa;
import co.com.bspstore.sgip.modelo.ProductoImagen;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

@Service
public class ServicioImagenes {

    /** El RF-63 admite cinco por producto, y el esquema lo hace cumplir. */
    private static final int MAXIMO_POR_PRODUCTO = 5;

    private final ProductoImagenRepositorio imagenes;
    private final ProductoRepositorio productos;
    private final EmpresaRepositorio empresas;
    private final AlmacenArchivos almacen;
    private final NormalizadorImagenes normalizador;

    /** Lado de la foto de producto, ya recortada a cuadrado. */
    private static final int LADO_PRODUCTO = 800;
    /** Cuadro máximo del logo. No se recorta: cabe entero dentro. */
    private static final int LADO_LOGO = 400;
    /**
     * Lado de la miniatura. El catálogo la pinta a unos 44 puntos y la
     * galería a 120; 240 deja ambas nítidas en una pantalla de densidad
     * doble y pesa unos 15 KB, frente a los 100 KB de la imagen entera.
     */
    private static final int LADO_MINIATURA = 240;

    public ServicioImagenes(ProductoImagenRepositorio imagenes,
                            ProductoRepositorio productos,
                            EmpresaRepositorio empresas,
                            AlmacenArchivos almacen,
                            NormalizadorImagenes normalizador) {
        this.imagenes = imagenes;
        this.productos = productos;
        this.empresas = empresas;
        this.almacen = almacen;
        this.normalizador = normalizador;
    }

    /** Las imágenes de un producto de la empresa de la sesión, en su orden de galería. */
    @Transactional(readOnly = true)
    public List<ProductoImagen> listar(Integer productoId) {
        return imagenes.findByEmpresaIdAndProductoIdOrderByOrden(
                ContextoEmpresa.empresaActual(), productoId);
    }

    /**
     * Sube una imagen a la galería de un producto: la valida, la normaliza a un cuadrado y guarda también su miniatura.
     * La primera imagen del producto queda como principal.
     *
     * @throws RecursoNoEncontradoException si el producto no es de la empresa
     * @throws ArchivoInvalidoException     si el archivo no es una imagen admisible o el producto ya tiene el máximo
     */
    @Transactional
    public ProductoImagen subirDeProducto(Integer productoId, MultipartFile archivo) {
        Integer empresa = ContextoEmpresa.empresaActual();

        // 1. El producto debe ser de la empresa de la sesión y tener espacio en su galería.
        // El producto tiene que ser de esta empresa. Si no se comprobara,
        // bastaría con poner el identificador de un producto ajeno en la
        // ruta para colgarle una imagen.
        productos.findByEmpresaIdAndId(empresa, productoId)
                .orElseThrow(() -> new RecursoNoEncontradoException(
                        "El producto indicado no existe en esta empresa."));

        int cuantas = imagenes.countByEmpresaIdAndProductoId(empresa, productoId);
        if (cuantas >= MAXIMO_POR_PRODUCTO) {
            throw new ArchivoInvalidoException(
                    "Un producto admite " + MAXIMO_POR_PRODUCTO + " imágenes y ya tiene "
                            + cuantas + ". Elimina alguna antes de subir otra.");
        }

        // 2. Se valida y se normaliza la imagen (y su miniatura) antes de tocar el disco.
        // Se normaliza antes de guardar: lo que llega al disco ya mide
        // igual que todo lo demás. Hacerlo al mostrar arreglaría una sola
        // pantalla y dejaría al documento exportable con el problema.
        byte[] original = almacen.leerValidado(archivo);
        byte[] normalizada = normalizador.cuadrada(original, LADO_PRODUCTO);
        // La miniatura sale del original y no de la ya reducida: encoger
        // dos veces acumula el desenfoque de cada interpolación.
        byte[] miniatura = normalizador.cuadrada(original, LADO_MINIATURA);

        // 3. Se guardan los archivos en el disco y, solo después, se inserta la fila que los referencia.
        // Los archivos se guardan antes de insertar la fila: si la
        // escritura falla, no queda una fila apuntando a un archivo
        // inexistente. Al revés sí puede quedar un archivo huérfano, que
        // es inofensivo.
        String ruta = almacen.guardar(normalizada, empresa, "productos");
        String rutaMiniatura = almacen.guardar(miniatura, empresa, "productos");

        // 4. La primera imagen es la principal; las demás se ordenan a continuación de la última.
        boolean esLaPrimera = cuantas == 0;
        short siguiente = (short) (imagenes.mayorOrden(empresa, productoId) + 1);
        return imagenes.save(new ProductoImagen(empresa, productoId, ruta, rutaMiniatura,
                siguiente, esLaPrimera, normalizada.length));
    }

    /**
     * Cambia cuál es la principal. Hay que apagar la anterior antes de
     * encender la nueva: el índice único sobre la columna generada
     * rechazaría tener dos a la vez, y con razón.
     */
    @Transactional
    public ProductoImagen marcarPrincipal(Integer imagenId) {
        Integer empresa = ContextoEmpresa.empresaActual();
        // 1. La imagen debe ser de la empresa de la sesión.
        ProductoImagen nueva = imagenes.findByEmpresaIdAndId(empresa, imagenId)
                .orElseThrow(() -> new RecursoNoEncontradoException(
                        "La imagen indicada no existe en esta empresa."));

        // 2. Se apaga la principal anterior (si es otra) y luego se enciende esta.
        imagenes.findByEmpresaIdAndProductoIdAndPrincipalTrue(empresa, nueva.getProductoId())
                .filter(anterior -> !anterior.getId().equals(imagenId))
                .ifPresent(ProductoImagen::dejarDeSerPrincipal);

        imagenes.flush();   // apaga la anterior antes de encender esta
        nueva.hacerPrincipal();
        return nueva;
    }

    /**
     * Borra una imagen: la fila y el archivo.
     *
     * Las imágenes sí se eliminan, a diferencia del resto del esquema,
     * donde nada se borra. Una foto equivocada no es un registro
     * contable: no hay nada que auditar en ella y dejarla desactivada
     * solo ocuparía sitio en la galería del producto.
     *
     * Si era la principal, otra ocupa su lugar. Un producto con imágenes
     * pero sin principal no aparecería en el catálogo exportable.
     */
    @Transactional
    public void eliminar(Integer imagenId) {
        Integer empresa = ContextoEmpresa.empresaActual();
        // 1. La imagen debe ser de la empresa de la sesión; se recuerda lo que hace falta para después de borrar la fila.
        ProductoImagen imagen = imagenes.findByEmpresaIdAndId(empresa, imagenId)
                .orElseThrow(() -> new RecursoNoEncontradoException(
                        "La imagen indicada no existe en esta empresa."));

        boolean eraLaPrincipal = imagen.isPrincipal();
        Integer productoId = imagen.getProductoId();
        String ruta = imagen.getRuta();
        String rutaMiniatura = imagen.getMiniaturaRuta();

        // 2. Se borra la fila.
        imagenes.delete(imagen);
        imagenes.flush();   // libera el orden y la marca de principal

        // 3. Si era la principal, otra ocupa su lugar.
        if (eraLaPrincipal) {
            imagenes.findByEmpresaIdAndProductoIdOrderByOrden(empresa, productoId)
                    .stream().findFirst()
                    .ifPresent(ProductoImagen::hacerPrincipal);
        }

        // Los archivos se borran al final: si algo falla antes, la fila
        // sigue apuntando a archivos que existen.
        // 4. Por último se borran los archivos (la imagen y su miniatura).
        almacen.borrar(ruta);
        if (rutaMiniatura != null) {
            almacen.borrar(rutaMiniatura);
        }
    }

    /**
     * Los bytes de la miniatura de una imagen.
     *
     * Las subidas anteriores a la V14 no tienen miniatura guardada, así
     * que se genera al vuelo desde la imagen completa. No se guarda en
     * ese momento a propósito: una petición de lectura que escribe en la
     * base y en el disco es una fuente de sorpresas —dos lectores
     * simultáneos escribiendo la misma fila, un GET que falla por disco
     * lleno— y son unas pocas imágenes de antes del cambio. Las nuevas
     * entran por la rama de arriba, que es la que importa.
     */
    @Transactional(readOnly = true)
    public byte[] miniaturaDe(Integer imagenId) {
        Integer empresa = ContextoEmpresa.empresaActual();
        // 1. La imagen debe ser de la empresa de la sesión.
        ProductoImagen imagen = imagenes.findByEmpresaIdAndId(empresa, imagenId)
                .orElseThrow(() -> new RecursoNoEncontradoException(
                        "La imagen indicada no existe en esta empresa."));
        try {
            // 2. Con miniatura guardada se lee tal cual; si no (subidas antiguas), se genera al vuelo desde la imagen completa.
            if (imagen.getMiniaturaRuta() != null) {
                return almacen.leer(imagen.getMiniaturaRuta());
            }
            return normalizador.cuadrada(almacen.leer(imagen.getRuta()), LADO_MINIATURA);
        } catch (IOException e) {
            throw new ArchivoInvalidoException(
                    "El archivo de esta imagen no está disponible.");
        }
    }

    /** Cambia el logo de la empresa de la sesión: lo valida, lo ajusta a un tamaño máximo sin recortarlo y lo guarda. */
    @Transactional
    public Empresa subirLogo(MultipartFile archivo) {
        Integer empresaId = ContextoEmpresa.empresaActual();
        // 1. La empresa de la sesión.
        Empresa empresa = empresas.findById(empresaId)
                .orElseThrow(() -> new IllegalStateException(
                        "La sesión apunta a una empresa que no existe: " + empresaId));

        // 2. Se valida y se normaliza el archivo, se guarda en el disco y la empresa pasa a apuntar a la nueva ruta.
        // El logo se ajusta, no se recorta: cortarlo le quitaría el nombre
        // a media empresa, y muchos son alargados.
        byte[] normalizado = normalizador.ajustada(
                almacen.leerValidado(archivo), LADO_LOGO);
        empresa.cambiarLogo(almacen.guardar(normalizado, empresaId, "logo"));
        return empresa;
    }

    /** La empresa de la sesión, para mostrar su logo y sus datos. */
    @Transactional(readOnly = true)
    public Empresa empresaActual() {
        Integer empresaId = ContextoEmpresa.empresaActual();
        return empresas.findById(empresaId)
                .orElseThrow(() -> new IllegalStateException(
                        "La sesión apunta a una empresa que no existe: " + empresaId));
    }
}
