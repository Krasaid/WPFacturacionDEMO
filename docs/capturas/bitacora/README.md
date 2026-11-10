# Capturas del panel de bitácora (v2.1)

AVD `wp_pruebas` a 360×640 dp, app de debug contra los emuladores con `scripts/seed-emulador.mjs`.
Movimientos hechos desde la app: el admin agregó 10 Audífono Bluetooth y envió 5 Cable USB-C 1m (01) a
Carrito Centro; el vendedor vendió 6 Cable 01 y 1 Audífono. 10-nov-2026.

Las capturas marcadas 2.1.2 (945×1680 px, también 360×640 dp) usan movimientos y ventas escritos con
la API del emulador, coherentes con el stock del seed: envío de 8 Cable 01 el jueves 5, envío de 3
Audífonos y venta de 2 Cable 01 ayer, y hoy dos ventas, 10 Fundas agregadas a la bodega y una venta en
Carrito Mercado sin movimiento (como las de una versión antigua).

La lista ocupa el 70 % de la altura de la pantalla con la franja "MODO PRUEBA" (449 de 640 dp) y cerca
del 74 % en el release, que no la tiene.

| Captura | Qué muestra |
|---|---|
| `cuadre-sin-diferencias.png` | Cuadre de Carrito Centro (2.1.2): dos productos cuadran; los del seed sin movimientos salen "sin referencia" |
| `cuadre-con-diferencia.png` | El mismo cuadre tras bajar a mano el Cable 01 de 9 a 2: arriba, en rojo, "⚠ -7" |
| `cuadre-detalle.png` | Detalle de esa fila: operaciones en frases y "Faltan 7 sin venta ni movimiento que lo explique" |
| `cuadre-compartir.png` | "Compartir cuadre" en el selector de Android |
| `cuadre-aviso-version-antigua.png` | Carrito Mercado con una venta de hoy sin movimiento VENTA: arriba, el aviso "Este carrito tiene ventas sin registro en la bitácora…" (2.1.2) |
| `home-admin.png` | Home del admin (Inventario) con la tarjeta "Bitácora de stock", sin abrir ningún menú (2.1.1) |
| `menu-admin.png` | Menú lateral: "Bitácora de stock" debajo de Carritos (2.1.1) |
| `menu-producto.png` | Menú de un producto con "Ver movimientos" (2.1.1) |
| `detalle-carrito.png` | Detalle de un carrito con "Movimientos de este carrito" (2.1.1) |
| `lista.png` | Pestaña Movimientos (2.1.2): agrupada por día ("Hoy", "Ayer"), cada fila como frase ("Vendedor Prueba vendió 1 · Pilas AA x4"), debajo "Carrito Centro · quedaban 13, quedan 12" y a la derecha la hora y la cantidad con signo (rojo si baja, verde si sube) |
| `movimientos-dias.png` | Más abajo, "jueves 5 de noviembre"; el envío de 8 sale dos veces, en la bodega (−8, en rojo por ser una baja de 5 o más) y en el carrito (+8) |
| `movimientos-carrito.png` | Filtrada por Carrito Centro: la segunda línea ya no repite el lugar ("quedaban 13, quedan 12") |
| `lista-vacia.png` | Filtros sin resultados: "No hay movimientos con estos filtros" |
| `error-sin-conexion.png` | AVD sin red: "Sin conexión. Estos datos se leen del servidor…" con Reintentar (2.1.2) |
| `error-sin-permiso.png` | Usuario sin rol ADMIN en `usuarios`: "Sin permiso para leer estos datos…" (2.1.2). El índice en construcción no se puede provocar en el emulador; lo cubre `CausaFalloTest` |
| `info-inmutable.png` | El ícono ⓘ: "Estos registros no se pueden modificar ni borrar" |
| `filtros.png` | Hoja inferior de filtros (por defecto, últimos 7 días) |
| `lista-filtro-producto.png` | Filtro de producto: el chip dice "Filtros (1)" |
| `detalle-envio.png` | Envío desde la bodega, con su contraparte en el carrito y "Verificar este producto" |
| `detalle-venta.png` | Venta con "Ver factura" y "Verificar este producto". La versión de la app ("app 2.1.2") solo sale aquí, ya no en la fila |
| `verificar-elegir.png` | Con un producto en el filtro, Verificar ofrece solo ese o todo el inventario |
| `verificar-confirmar.png` | La revisión completa pide confirmación |
| `verificar-progreso.png` | Revisión en curso |
| `verificar-sin-inconsistencias.png` | "Todo el stock tiene registro". Los productos del seed no tienen movimientos: salen como inicio del registro |
| `verificar-producto-con-inconsistencias.png` | Solo Cable 01, tras dos cambios a mano sin movimiento: Carrito Centro (9 → 2) y bodega (35 → 30) |
| `verificar-con-inconsistencias.png` | Los mismos dos cambios en la revisión completa |

Un cambio sin movimiento en un producto que no tiene ningún movimiento no se puede detectar: no hay
cadena contra la cual comparar, y sale como inicio del registro.
