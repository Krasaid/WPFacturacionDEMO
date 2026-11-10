# Notas de la versión 2.1

## Cuadre de inventario (2.1.2)

Al abrir la **Bitácora de stock** se ve primero el **Cuadre**. Se elige un carrito (o la bodega) y las
fechas; por defecto, los últimos 7 días. Para cada producto muestra la cuenta completa:

**Inicial + Recibido − Vendido + Anulado − Retirado = Debería haber**, y al lado lo que **Hay**.

- Si lo que hay no coincide con lo que debería haber, la fila sale arriba, en rojo, con la diferencia
  (por ejemplo "⚠ −8": faltan 8). Las que cuadran salen con "✔".
- Arriba, un resumen: "RUTA 1, del 4 al 10 de noviembre: 23 productos cuadran, 1 tiene diferencia".
- Las ventas se cuentan siempre, aunque se hayan hecho con una versión anterior de la app. Las ventas
  anuladas no cuentan como vendidas, y un producto unificado con otro se suma al que se quedó.
- Al tocar un producto se ven sus operaciones en orden ("Juan vendió 2 · ticket #A1B2C3 · 5 nov 10:15",
  "Admin envió 7…") y al final cuánto falta o sobra. Tocando una venta se abre su factura.
- **Compartir cuadre** manda el resumen como texto, por WhatsApp, correo o la app que se elija.
- Algunos productos salen con "—" y la nota "Sin movimiento de referencia": hasta que tengan un envío,
  un retiro o una venta hecha con esta versión, no hay un punto de partida para saber si falta algo.
- Si un carrito tiene ventas en esas fechas que no dejaron registro en la bitácora, arriba sale el aviso
  **"Este carrito tiene ventas sin registro en la bitácora. El teléfono que las hizo usa una versión
  antigua de la app"**. Esas ventas se cuentan igual en el cuadre; el aviso indica que ese teléfono
  todavía necesita la versión nueva.

La lista de movimientos de siempre sigue en la segunda pestaña, **Movimientos**, con Verificar, y ahora
se lee más fácil:

- Agrupada por día: **Hoy**, **Ayer**, **jueves 5 de noviembre**…
- Cada movimiento es una frase: "Juan vendió 2 · Raqueta Finder", "Admin envió 8 a RUTA 1 · Cable
  USB-C". Debajo, cuánto había y cuánto quedó: "RUTA 1 · quedaban 9, quedan 7" (el lugar no se repite
  si ya se filtró por un carrito o por la bodega).
- A la derecha, la hora y la cantidad con signo: en rojo si baja, en verde si sube.
- La versión de la app que hizo el movimiento ya no está en la lista; se ve al tocarlo, en el detalle.

Si la pantalla no puede cargar, dice por qué: **sin conexión** (revisar el internet), **índice en
construcción** (Firestore todavía prepara los datos: esperar unos minutos), **sin permiso** (solo un
administrador ve la bitácora) o, si simplemente no hay nada con esos filtros, que **no hay
movimientos**.

## Bitácora de stock

El administrador tiene una pantalla nueva: **Bitácora de stock**. Se abre desde la tarjeta que aparece
arriba en Inventario, desde el menú (debajo de Carritos), desde "Ver movimientos" en el menú de cada
producto y desde "Movimientos de este carrito" al abrir un carrito. Los vendedores no la ven.

Muestra cada vez que cambió el stock, en la bodega o en un carrito, del más reciente al más antiguo:

- Qué pasó: venta, anulación, envío, retiro, stock agregado, producto creado o unificado.
- Qué producto (con su código), dónde, cuántas unidades entraron o salieron y cuántas había antes y
  después.
- Quién lo hizo, cuándo y con qué versión de la app.

Se puede buscar por producto, por bodega o carrito, por persona, por tipo y por fechas. Al abrir la
pantalla se ven los últimos 7 días; el botón **Filtros** dice cuántos hay activos. El botón **Bajas de 5 o
más** deja solo las salidas grandes, que además se ven en rojo.

Al tocar un movimiento se ve el detalle. Si es una venta, se puede abrir la factura. Si es un envío o
un retiro, se ve también lo que pasó del otro lado (la bodega o el carrito).

Estos registros no se pueden modificar ni borrar desde ningún teléfono, tampoco con la cuenta de
administrador. El ícono de información (ⓘ) lo recuerda.

## Verificar inventario

El botón **Verificar** revisa que cada unidad tenga su registro. Se puede revisar un solo producto (desde
el detalle de un movimiento, o con un producto elegido en los filtros), que es casi inmediato, o todo
el inventario, que lee toda la historia y pide confirmación antes de empezar. Si el stock de algún producto cambió sin pasar por la app, aparece como **Cambio sin
registro**, con lo que debería haber, lo que hay y entre qué dos movimientos ocurrió. Si todo cuadra,
dice **Todo el stock tiene registro**.

Los productos que ya existían antes de que empezara el registro aparecen como **Inicio del registro**:
no es un error, solo indica desde cuántas unidades se empezó a contar.

Para investigar un reclamo concreto (por ejemplo, "faltan raquetas"), conviene revisar solo ese producto.
