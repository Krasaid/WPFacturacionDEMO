# Capturas de la v2 en pantalla chica

AVD `wp_pruebas` forzado a 360×640 dp (`adb shell wm size 1080x1920`, `adb shell wm density 480`),
app de debug contra los emuladores, datos de `scripts/seed-emulador.mjs` y una venta de 5 productos
(8 unidades) del vendedor en Carrito Centro. 7-nov-2026, `main` en `8d48982` más
`fix/codigo-top-ganancia`.

| Captura | Pantalla | Se corta o se encima |
|---|---|---|
| `vender-ticket-5-productos.png` | Vender con el ticket armado | El total y Cobrar se ven sin desplazar. Del ticket solo cabe una línea completa |
| `vender-ticket-5-productos-desplazado.png`, `vender-ticket-5-productos-final.png` | Ticket desplazado | Las líneas no se enciman; el ticket se desplaza por dentro |
| `factura-5-productos.png` | Factura al cobrar | Nada |
| `mis-articulos-dia.png` | Mis artículos, Día, más vendidos | Nada; caben dos productos |
| `mis-articulos-corte-del-dia.png`, `mis-articulos-corte-del-dia-desplazado.png` | Mis artículos, corte del día | La lista mide unos 42 dp: se ve un producto a la vez |
| `top-ganancia.png` | Corte diario, Top Ganancia Extra | Nada |
| `productos-vendidos.png` | Productos más vendidos, Día | Nada. El código va en la línea de detalle |

## Medidas en Vender (360×640 dp)

- Tira de productos: 100 dp (antes de F10, 90 dp fijos).
- Ticket: 115 dp. Una línea simple ocupa unos 40 dp; una con aviso de descuento, unos 90 dp.
- Con o sin los 10 dp de F10, a este tamaño se ve una línea del ticket y poco más. El espacio se lo
  llevan la búsqueda, la tira de productos y los avisos de descuento de cada línea.

## Detalles de texto vistos (de antes de la v2)

- "1 tickets" y "1 uds." en plural (Mis artículos y Productos más vendidos).
