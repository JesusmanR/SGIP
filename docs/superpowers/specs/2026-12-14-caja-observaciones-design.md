# Observaciones de la caja (2026-12-14) — diseño corto

El usuario probó la muestra (develop f0ffac3) y reportó 8 observaciones. Este documento registra la causa raíz
de cada una, reproducida en una pila desechable con Chrome, y lo que se decide. El impuesto al consumo (INC)
es una función nueva y va en su propio diseño; aquí solo se anota.

## Causas encontradas

| # | Observación | Causa raíz (verificada) |
|---|-------------|-------------------------|
| 1 | Con el menú plegado aparece otra barra de desplazamiento | El `<nav>` del menú lateral desborda (674 px visibles de 898) y muestra su barra vertical dentro del riel de 75 px. |
| 2 | Falta el impuesto al consumo | No existe: el sistema solo modela IVA. Función nueva, con diseño propio. |
| 3 | En la caja no se ven productos y el buscador no busca mientras se escribe | `BuscadorProducto` solo busca al enviar (Enter o «Buscar»); con el campo vacío no se lista nada. |
| 4 | Al elegir «Identificar cliente» no cambia lo señalado | `aria-pressed` de los dos botones depende solo de `cliente`, no del modo: mientras se busca, sigue marcado «Consumidor final». |
| 5, 7 | Consumidor final «no deja» vender; se pide venta con un clic | La venta a consumidor final sí funciona (201), pero exige pulsar «Agregar pago» aunque el monto ya viene lleno con el total: «Cobrar» queda deshabilitado sin explicar por qué. |
| 6 | Un cliente creado con 1234567890 no aparece | En la copia del usuario el cliente sí está guardado, con identificación 123456789 y teléfono 1234567890. Además, al usarlo en un domicilio el servidor rechazaba la venta (ver 8), lo que parecía que no se había guardado. |
| 8 | Contra entrega no deja registrar la venta | `RegistradorDeVenta` llama a `ServicioClientes.exigirDatosDeDomicilio`, que exige teléfono, dirección y ciudad **en la ficha del cliente**, aunque el domicilio de la venta ya los trae. Respuesta: 400 «Para un domicilio faltan datos del cliente: teléfono, dirección.». |

Sobre el consumidor final: la DIAN usa la identificación **222222222222** (doce doses) para el consumidor
final. SGIP ya la usa (V41, `ServicioClientes.IDENTIFICACION_CONSUMIDOR_FINAL`). No hay cambio.

## Decisiones

1. **Menú plegado:** el riel plegado no muestra barra de desplazamiento (sigue desplazándose con la rueda y el
   teclado). El menú abierto usa una barra fina y discreta. Sin desborde horizontal en ningún estado.
2. **INC:** diseño aparte (`2026-12-14-impuesto-consumo-design.md`), con la aprobación del usuario.
3. **Buscador de la caja:**
   - Mientras se escribe (desde 2 caracteres, con espera de 250 ms y descarte de respuestas viejas) se muestran
     los productos que coinciden, para agregarlos con un clic.
   - Enter sigue funcionando igual para el lector de códigos de barras.
   - Con el campo vacío se muestra una cuadrícula de productos para empezar a vender sin escribir: los primeros
     12 vendibles por nombre. Para eso, `GET /api/v1/caja/productos?q=` con `q` vacío devuelve esos 12.
4. **Selector de cliente:** «Identificar cliente» queda marcado mientras se busca, se crea o se corrige un
   cliente, y cuando hay uno elegido. «Consumidor final» queda marcado solo cuando no hay cliente y no se está
   identificando a nadie.
5. **Venta con un clic (5 y 7):** «Consumidor final» sigue siendo lo que viene por omisión. Si no hay pagos
   agregados y el medio elegido cubre exactamente lo que falta, «Cobrar» queda habilitado y, al pulsarlo,
   agrega ese pago y registra la venta. En efectivo, «Recibido» vacío cuenta como pago exacto. Con varios
   medios se sigue usando «Agregar pago». El aviso junto a «Cobrar» explica qué falta cuando no se puede cobrar (*enmienda 2026-12-19: va encima del botón, para que el resumen fijo no lo deje fuera de la vista, y también repite el error de «Agregar pago»*).
6. **Cliente:** no cambia el código. Se le explica al usuario qué pasó.
7. **Contra entrega (8):**
   - Para un domicilio, la ficha del cliente solo tiene que identificarlo (no ser el consumidor final, y tener
     nombre e identificación). *Enmienda 2026-12-19: el Consumidor final ya sirve para un domicilio sin factura
     (ver la enmienda de §6 en `2026-11-09-caja-design.md`); un cliente identificado sigue necesitando nombre e
     identificación.*
   - El teléfono, la dirección y la ciudad son los del domicilio de la venta, que ya se validan en
     `NormalizadorDeVenta`.
   - El mensaje deja de culpar a la ficha del cliente.

8. **Orden de caja registradora (pedido del usuario, 2026-12-14):**
   - La caja funciona como una caja registradora: primero los productos, luego el cliente.
   - La sección «01 Productos» (buscador, cuadrícula y carrito) va primero, con el foco en el buscador al
     abrir la caja. «02 Cliente» va después, con «Consumidor final» ya elegido.
   - El resumen y «Cobrar» siguen a la derecha.
   - En el celular el orden también es productos → cliente → cobro.
   - El aviso «Escanea o busca un producto para empezar la venta» sigue en su lugar.

## Fuera de alcance

- La búsqueda de clientes por teléfono.
- Guardar en la ficha del cliente los datos del domicilio.
