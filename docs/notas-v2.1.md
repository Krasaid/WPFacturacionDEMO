# Notas de la versión 2.1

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
