# Capturas del panel de bitácora (v2.1)

AVD `wp_pruebas` a 360×640 dp, app de debug contra los emuladores con `scripts/seed-emulador.mjs`.
Movimientos hechos desde la app: el admin agregó 10 Audífono Bluetooth y envió 5 Cable USB-C 1m (01) a
Carrito Centro; el vendedor vendió 6 Cable 01 y 1 Audífono. 10-nov-2026.

La lista ocupa el 70 % de la altura de la pantalla con la franja "MODO PRUEBA" (449 de 640 dp) y cerca
del 74 % en el release, que no la tiene.

| Captura | Qué muestra |
|---|---|
| `home-admin.png` | Home del admin (Inventario) con la tarjeta "Bitácora de stock", sin abrir ningún menú (2.1.1) |
| `menu-admin.png` | Menú lateral: "Bitácora de stock" debajo de Carritos (2.1.1) |
| `menu-producto.png` | Menú de un producto con "Ver movimientos" (2.1.1) |
| `detalle-carrito.png` | Detalle de un carrito con "Movimientos de este carrito" (2.1.1) |
| `lista.png` | Cabecera compacta y lista: bodega y carrito juntos, del más reciente al más antiguo. Bajas de 5 o más en rojo |
| `info-inmutable.png` | El ícono ⓘ: "Estos registros no se pueden modificar ni borrar" |
| `filtros.png` | Hoja inferior de filtros (por defecto, últimos 7 días) |
| `lista-filtro-producto.png` | Filtro de producto: el chip dice "Filtros (1)" |
| `detalle-envio.png` | Envío desde la bodega, con su contraparte en el carrito y "Verificar este producto" |
| `detalle-venta.png` | Venta con "Ver factura" y "Verificar este producto" |
| `verificar-elegir.png` | Con un producto en el filtro, Verificar ofrece solo ese o todo el inventario |
| `verificar-confirmar.png` | La revisión completa pide confirmación |
| `verificar-progreso.png` | Revisión en curso |
| `verificar-sin-inconsistencias.png` | "Todo el stock tiene registro". Los productos del seed no tienen movimientos: salen como inicio del registro |
| `verificar-producto-con-inconsistencias.png` | Solo Cable 01, tras dos cambios a mano sin movimiento: Carrito Centro (9 → 2) y bodega (35 → 30) |
| `verificar-con-inconsistencias.png` | Los mismos dos cambios en la revisión completa |

Un cambio sin movimiento en un producto que no tiene ningún movimiento no se puede detectar: no hay
cadena contra la cual comparar, y sale como inicio del registro.
