# Registro de decisiones de arquitectura

Cada archivo documenta una decisión técnica que costó pensarla y que
alguien podría revertir por desconocimiento. El formato es corto a
propósito: contexto, decisión, consecuencias y estado.

Una decisión no se edita cuando cambia de opinión. Se marca como
superada y se escribe una nueva que la reemplace, con su número
siguiente. El historial es justamente lo que da valor al registro.

Cuando una decisión posterior afecta a una anterior sin reemplazarla,
la anterior recibe una **nota posterior** al final que apunta a la
nueva. La decisión original se deja tal como se escribió.

## Índice

| | Decisión | Estado |
|---|---|---|
| 0001 | Arquitectura de tres componentes sobre una API REST | vigente · ver notas |
| 0002 | PBKDF2 para derivación de contraseñas | vigente |
| 0003 | Los precios de venta se calculan en una vista | vigente · ver nota |
| 0004 | Los umbrales tributarios se almacenan en UVT | vigente · ver nota |
| 0005 | La factura electrónica se emite fuera de la transacción de venta | vigente |
| 0006 | El umbral de envío se mide sobre el subtotal | vigente |
| 0007 | La lectura de listas de precios se abstrae tras una interfaz | vigente |
| 0008 | MySQL 9.7 LTS como motor | vigente · ver nota |
| 0009 | Sistema de diseño de la interfaz | vigente · ver nota; en parte reemplazada por 0034 (tipografía y marco) |
| 0010 | React y React Native en lugar de Kotlin y Swing | vigente · ver notas; la parte de React Native la reemplaza la 0040 |
| 0011 | Aislamiento multiempresa por columna, en una sola base | vigente |
| 0012 | Operación sin conexión con cola e idempotencia | vigente · ver nota (sin construir; la 0040 no la cumple) |
| 0013 | Las cantidades son enteras: la presentación es la unidad | vigente |
| 0014 | La existencia negativa es la deuda de reposición | vigente · ver nota |
| 0015 | Suscripción: un mes gratis y tres estados de empresa | vigente · ver notas |
| 0016 | La tributación se reparte en dos capas | vigente · ver nota |
| 0017 | Las imágenes se normalizan al subirlas y se sirven por direcciones inmutables | vigente · ver nota |
| 0018 | Java 25 y Spring Boot 4.1 en el backend | vigente · ver notas |
| 0019 | La deuda de reposición se declara aparte, no se resta del inventario | vigente |
| 0020 | La plataforma administra las empresas desde fuera, y no entra en ellas | vigente |
| 0021 | La simulación del umbral repite la fórmula de la vista, y una prueba la sostiene | vigente |
| 0022 | El mes de prueba es un mes de calendario, no treinta días | sustituida por 0031 |
| 0023 | Flyway gobierna las migraciones desde la V32 | vigente |
| 0024 | Los impuestos son opcionales: una empresa vende sin configurarlos | vigente |
| 0025 | El precio de venta y el porcentaje se escriben por producto | vigente |
| 0026 | El acento del producto pasa a morado; reemplaza la paleta de la 0009 | vigente · ver nota |
| 0027 | Versiones seguras: LTS en Java y Node, último parche estable en las librerías | vigente |
| 0028 | El bloqueo de una cuenta caduca y la plataforma puede levantarlo | vigente |
| 0029 | El precio se calcula solo para la empresa que pregunta | vigente |
| 0030 | «Hoy» lo pone la aplicación, en la hora de Bogotá, y se pasa a cada consulta | vigente |
| 0031 | La prueba son 30 días | vigente · ver nota |
| 0032 | El administrador autoriza en la caja con un PIN | vigente |
| 0033 | El saldo a favor es del cliente identificado y no vence | vigente |
| 0034 | El marco de la app pasa al diseño nuevo | vigente |
| 0035 | El PDF del recibo se genera con Apache PDFBox | vigente |
| 0036 | El correo saliente tiene dos modos (registro y smtp) y se envía fuera de la petición | vigente |
| 0037 | La sesión del navegador va en una cookie httpOnly | vigente |
| 0038 | El impuesto al consumo es un tipo más del catálogo | vigente |
| 0039 | Cada administrador registra su propio negocio | vigente · ver nota |
| 0040 | La app del celular y del escritorio es la web instalable | vigente · ver nota |
| 0041 | Crear la cuenta e iniciar sesión con Google: botón oficial y verificación del ID token en el back; el vínculo es el `sub` | vigente |

## Las cuatro que conviene leer antes de escribir código

**0011** y **0015** describen dos reglas que el esquema guarda pero no
hace cumplir: filtrar por empresa en toda lectura, y no admitir
escrituras de una empresa desactivada. Las dos se resuelven en un único
punto, y las dos son defectos que no se manifiestan en desarrollo.

**0016** explica por qué los datos tributarios están partidos entre la
plataforma y la empresa, y por qué la tarifa de ICA es la única
excepción. Alguien que no lo sepa va a querer «ordenarlo» moviéndola al
catálogo.

**0004** explica por qué el impuesto sobre las ventas no es una tarifa
única en este dominio. Es la regla de negocio que más fácil se
implementa mal.
