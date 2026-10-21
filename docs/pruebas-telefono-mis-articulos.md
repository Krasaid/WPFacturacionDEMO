# Pruebas en el teléfono: Mis artículos

Rama `feature/mis-articulos` (se instala después de `fix/fusionar-duplicados`).

## Preparación

- Reglas del blindaje de ventas publicadas.
- Regla de lectura de `movimientos` para el vendedor (fase 3 de `docs/reglas-mis-articulos.md`).
- Índices desplegados con `firebase deploy --only firestore:indexes` y en estado "Habilitado".
  **Hoy y Mes también los usan** (lista de ventas anuladas): sin ellos la pantalla muestra un
  error de configuración. Si Firestore pide uno distinto, copiar su definición a
  `firestore.indexes.json` y desplegar (no crearlo desde el enlace del error).
- Un vendedor con carrito asignado y algunas ventas de hoy y de días anteriores. Ideal: un
  segundo vendedor en el mismo carrito, el admin en otro teléfono y la impresora térmica.

Anote en cada prueba ✅ / ❌ y, si falla, qué mensaje apareció.

## Menú

1. **Cuatro pestañas con texto.** En un teléfono de pantalla chica (360 dp), el menú inferior
   muestra Vender, Mi carrito, Mis ventas y Artículos, con el texto completo en las cuatro.

## Día y Mes (fases 1 y 2)

2. **Hoy.** Artículos → Día: dice "Hoy, …". Resumen: artículos vendidos, tickets, productos,
   total y tu ganancia. Lista "Más vendidos" ordenada por unidades.
3. **Coincide con Mis ventas.** El mismo día en Mis ventas: el número de tickets, el total
   vendido y "Mi ganancia" son **iguales** a los de Artículos.
4. **Anuladas.** Anular una venta de hoy: al volver a Artículos, sus unidades, total y ganancia
   ya no cuentan, y Mis ventas sigue coincidiendo.
5. **Producto fusionado.** Con un producto vendido hoy que el admin luego fusiona con otro: en
   Artículos aparece en una sola fila con el nombre del que se quedó (puede tardar hasta 5
   minutos en notarse, porque la lista de fusionados se guarda en memoria ese tiempo).
6. **Día pasado.** Tocar la fecha y elegir un día anterior con ventas: se muestran sus
   artículos. Con ‹ › se mueve día a día; no deja ir a un día futuro.
7. **Caché de días cerrados.** Abrir un día pasado con señal. Luego activar el modo avión y
   volver a abrir ese mismo día: **se muestra igual** (sale de la caché del teléfono). Hoy, en
   cambio, sin señal muestra el error con "Reintentar".
8. **Mes.** Chip Mes: resumen y "Más vendidos" del mes. La suma debe coincidir con Mis ventas en
   modo Mes. La segunda vez que se abre el mes carga más rápido (solo pide hoy y los días que
   falten).
9. **Sin ventas.** Un día sin ventas: resumen en 0 y "No vendiste artículos en este período".

## Año (fase 2, ajuste)

10. **Totales por mes.** Chip Año: artículos, tickets, total y ganancia del año, y una fila por
    mes hasta el actual. Los meses sin ventas se ven atenuados. Sin lista de productos.
11. **Coincide con Mes.** Los números de un mes en Año son iguales a los del chip Mes de ese mes
    (artículos, tickets, total y ganancia).
12. **Elegir año.** Tocar el año: lista con el actual y los 5 anteriores. Un año pasado muestra
    sus 12 meses; abrirlo de nuevo carga al instante (los meses cerrados quedan guardados).
13. **Anuladas en el año.** Anular una venta de hoy: los artículos y tickets del mes actual bajan.

## Corte del día (fase 3)

14. **Corte de hoy.** Día (hoy) → chip "Corte del día": una fila por producto del carrito con
    Inicio, Recibido, Vendido, Devuelto, Retirado y Queda. Arriba: "Vendido N · Queda N en el
    carrito".
15. **Movimientos del día.** Durante el día: el admin envía 5 unidades de un producto, el
    vendedor vende 2 y anula 1, el admin retira otro producto. Cada fila muestra esos números y
    **cuadra** (inicio + recibido − vendido + devuelto − retirado = queda).
16. **No cuadra.** En Firestore Console, cambiar a mano `cantidad_disponible` de un producto del
    carrito (simula un cambio sin movimiento). La fila se ve en rojo con "No cuadra: las cuentas
    dan X y quedan Y. Avisa al administrador." y arriba "1 productos no cuadran". Volver el valor
    como estaba.
17. **Dos vendedores.** Con otro vendedor en el mismo carrito que vende hoy: aparece "Vendido por
    ti N · Vendido por otros N" en las filas.
18. **Fusión en el carrito.** Si hoy el admin fusionó un producto que estaba en este carrito: el
    que se quedó muestra el recibido; el duplicado aparece con retirado y queda 0; los dos cuadran.
19. **Día pasado.** Elegir un día anterior con movimientos: el corte usa el "después" del último
    movimiento de ese día como "queda".
20. **Día anterior a la versión nueva.** Un día con ventas pero sin movimientos registrados:
    solo "Vendido N · Queda N" (o solo vendido si es un día pasado) y la nota "Desglose
    disponible desde la nueva versión".
21. **Sin carrito.** Con un vendedor sin carrito asignado: "No tienes un carrito asignado."

## Imprimir (fase 4)

22. **Impresión normal.** En el corte de hoy, **Imprimir corte de artículos**. Sale: título,
    fecha, vendedor, **nombre del carrito** (no su código), tabla con Producto, Rec, Dev, Ven, Qda,
    totales. Ninguna línea se parte (32 columnas).
23. **Carrito sin nombre legible.** Imprimir con el modo avión recién activado y sin haber
    impreso antes en la sesión: si no se puede leer el carrito, sale su código, como antes.
24. **Nombres largos.** Un producto con nombre largo sale cortado, sin desordenar las columnas.
25. **Filas que no cuadran.** Repetir la prueba 16 e imprimir: esa fila empieza con "!" y al final
    sale "1 productos no cuadran, avisa al administrador." y "! = no cuadra".
26. **Día sin movimientos.** Imprimir el corte de la prueba 20: tabla solo con Ven y Qda, y la nota.
27. **Sin impresora guardada.** Desde el menú Cambiar impresora (quita la guardada) e imprimir:
    se abre el selector de impresora y luego imprime.
28. **Impresora apagada.** Apagar la impresora e imprimir: "No se pudo imprimir" con el mensaje de
    impresora no encontrada y los botones Reintentar / Cerrar. Encenderla y Reintentar: imprime.
29. **Se apaga a mitad.** Apagar la impresora mientras imprime un corte largo: mensaje de
    impresión interrumpida.
30. **Permiso Bluetooth.** Negar el permiso de Bluetooth: aviso "Se necesita permiso de Bluetooth
    para imprimir" y no imprime.
31. **La factura sigue igual.** Imprimir una factura desde Mis facturas: sale como antes (el envío
    de la impresora se reorganizó para compartirlo con el corte).
