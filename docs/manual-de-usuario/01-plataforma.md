# Capítulo 1. Plataforma (BSP)

La plataforma es quien administra el sistema para todas las tiendas. Su usuario no pertenece a ninguna empresa: no ve ventas, catálogos ni clientes de nadie. Solo ve dos secciones.

Cubre los casos de uso [CU-30](../casos-de-uso/CU-30-gestionar-empresas-de-la-plataforma.md) y [CU-31](../casos-de-uso/CU-31-mantener-los-datos-tributarios-nacionales.md), además de entrar y salir (ver el capítulo 2).

## Entrar

1. Abre la dirección del sistema.
2. Escribe tu correo y tu contraseña y pulsa «Iniciar sesión».
3. Llegas a **Empresas**.

## Empresas

En el menú, grupo **Plataforma**, pulsa «Empresas». Verás la lista de las empresas con su estado.

![Lista de empresas](img/plataforma-empresas.png)

### Dar de alta una empresa

1. Pulsa el botón para crear una empresa.
2. Elige el tipo de documento y escribe el **Número** del NIT, sin el dígito de verificación.
3. Escribe la razón social (obligatoria) y los demás datos.
4. Guarda. La empresa aparece en la lista.

### Ver la ficha, activar o desactivar

Abre una empresa de la lista para ver su ficha y los usuarios que tiene.

![Ficha de una empresa](img/plataforma-ficha-empresa.png)

- **Desactivar:** pulsa «Desactivar», escribe un «Motivo (opcional)» que queda en la bitácora y confirma con «Sí, desactivar». Una empresa desactivada conserva consulta pero no se puede escribir en ella. Nada se borra.
- **Activar:** pulsa «Activar» y confirma con «Sí, activar».

### Cambiar el NIT o la razón social

El administrador de una empresa no puede cambiar estos dos datos; los cambia la plataforma. En la ficha, sección **Identidad**, edita el dato y escribe un motivo. Queda anotado quién lo cambió y por qué.

## Datos tributarios

Menú **Datos tributarios**. Reúne lo que es igual para todas las tiendas: la UVT de cada año y los impuestos.

![Datos tributarios](img/plataforma-tributario.png)

1. Revisa el resumen. Si falta la UVT del año que viene, aparece una alerta.
2. Carga o corrige la UVT y las tarifas.
3. Guarda.

Si falta la UVT de un año, nadie deja de vender: el efecto es solo sobre las empresas responsables de IVA con la exclusión por umbral activada.

## Salir

Pulsa «Salir» al pie del menú.
