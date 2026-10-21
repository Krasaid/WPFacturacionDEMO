# Pruebas en el teléfono: blindaje de ventas

## Preparación

- Reglas de las fases 1 y 2 publicadas, índice de `movimientos` en estado "Habilitado".
- App nueva instalada. Ideal: dos teléfonos (uno con un **vendedor**, otro con el **admin**).
- Un carrito de prueba asignado al vendedor y un producto de prueba con stock en el almacén.
- Tenga abierta Firestore Console para verificar `ventas`, `carritos/{id}/stock` y
  `carritos/{id}/movimientos`.

Anote en cada prueba: ✅ / ❌ y, si falla, qué mensaje apareció.

## A. Venta normal

1. **Venta simple.** Vender 2 unidades. Debe abrir la factura y el stock bajar en 2. En el admin,
   Detalle del carrito → **Historial del carrito**: fila `Venta −2`, `Carrito: X → X−2`, quién
   y la hora; abajo `Venta: {id}`.
2. **Venta de varios productos.** Un ticket con 2 productos distintos: un movimiento `VENTA` por
   producto, los dos con el mismo id de venta. En Firestore, los items del ticket se llaman
   `000`, `001`.

## B. Venta sin señal (lo principal)

3. **Sin señal desde el inicio.** Modo avión, armar un ticket, tocar Cobrar. Debe salir el
   diálogo "No se pudo confirmar la venta". El ticket sigue igual y Cobrar sigue activo.
   Quitar el modo avión y tocar Cobrar otra vez: **una sola venta** en Mis facturas y el stock
   baja **una sola vez**.
4. **Señal que se cae a mitad del cobro.** Tocar Cobrar y activar el modo avión enseguida. Si
   sale el diálogo, quitar el modo avión y tocar Cobrar otra vez. Resultado esperado: **una
   sola venta** en `ventas` y un solo movimiento `VENTA` por producto. Repetirlo 3 o 4 veces,
   porque el momento exacto cambia.
5. **Editar el ticket sin señal después del error.** Tras el diálogo de la prueba 3, con el modo
   avión puesto, intentar agregar un producto o cambiar una cantidad. Debe salir "Sin conexión.
   Espera a tener señal para confirmar si la venta anterior se registró." y **no** cambiar el
   ticket.
6. **Editar con señal después del error.** Igual que la 5, pero quitar el modo avión antes de
   editar:
   - si la venta no se guardó, la edición se hace normalmente;
   - si sí se guardó (prueba 4), sale "La venta anterior sí se registró", se abre la factura y
     el ticket queda vacío.
7. **Cambiar de pantalla después del error.** Tras el diálogo, ir a Mi carrito y volver a Vender
   (con señal): la app comprueba sola y avisa si la venta se registró.
8. **Cerrar la app después del error.** Tras el diálogo, cerrar la app del todo, abrirla y entrar
   a Vender: misma comprobación que en la 7.
9. **Bloqueo mientras procesa.** Tocar Cobrar y enseguida intentar tocar un producto, mantener
   presionada una línea o tocar Cobrar otra vez. El botón dice "Procesando venta…" y sale
   "Espera a que termine la venta en curso". Nada cambia.
10. **Stock insuficiente.** Con el mismo vendedor abierto en dos teléfonos: en el A, armar un
    ticket con todas las unidades de un producto, sin cobrar; en el B, vender 1 unidad de ese
    producto; volver al A y cobrar. Debe salir "Stock insuficiente de …" **en uno o dos
    segundos** (antes tardaba porque se reintentaba 5 veces).

## C. Anulación

11. **Anular una venta del día.** Las unidades vuelven al carrito. Historial: `Anulación +N`,
    `Carrito: X → X+N`.
12. **Anular un producto retirado, como vendedor.** Vender 1 unidad; el admin retira ese producto
    del carrito; el vendedor intenta anular la venta. Debe salir "Este producto ya fue retirado
    del carrito. Pide al administrador que anule la venta." y la venta sigue sin anular.
13. **Anular un producto retirado, como admin.** Misma venta de la 12, anulada por el admin desde
    Corte diario. Debe anularse; `stock_almacen` del producto sube en N. En **Historial del
    carrito**: `Anulación +N`, `Almacén: X → X+N (ya no estaba en el carrito)`.

## D. Envío de stock al carrito

14. **Producto nuevo en el carrito.** Enviar un producto que el carrito no tiene: no pregunta
    nada. Historial: `Envío +N`, `Carrito: 0 → N`.
15. **Precio distinto → Actualizar.** El carrito tiene unidades a $10. Cambiar en el inventario
    el precio base a $12 y enviar más unidades. Debe preguntar "El carrito tiene este producto a
    $10.00 y el inventario a $12.00…". Elegir **Actualizar a $12.00**: el carrito queda a $12.
    Historial: `Envío +N` y "Precio actualizado: $10.00 → $12.00".
16. **Precio distinto → Mantener.** Igual que la 15 con otro producto, eligiendo **Mantener
    $10.00**: se suman las unidades y el carrito sigue a $10 (y con el mismo costo). En el
    historial no aparece la línea de precio.
17. **Precio distinto → Cancelar.** Igual que la 15, eligiendo **Cancelar** (o tocando fuera del
    diálogo): no se envía nada; el almacén y el carrito no cambian; el botón Enviar vuelve a
    estar activo.
18. **Las dos entradas.** Repetir la 15 desde Inventario → Enviar a carrito y desde Detalle del
    carrito → botón + (Transferir). En las dos debe preguntar y el diálogo de envío debe
    quedarse abierto hasta que termine.
19. **El precio cambia mientras se pregunta.** Con dos teléfonos de admin: A llega a la pregunta
    ($10 → $12); B cambia el precio a $13; A toca "Actualizar a $12.00". Debe volver a preguntar,
    ahora con $13.00.
20. **Carrito con 0 unidades.** Vender todas las unidades de un producto (queda en 0 sin
    retirarlo), cambiar su precio en el inventario y enviar. **No** debe preguntar. El carrito
    queda con el precio nuevo e Historial muestra "Precio actualizado: $X → $Y".
21. **Cambio de descuento.** Cambiar el descuento máximo de un producto en el inventario y enviar
    más unidades al carrito que ya lo tiene. Historial: "Descuento máx.: X% → Y%".

## E. Retiro

22. **Retirar.** Retirar un producto con unidades: `stock_almacen` sube en esas unidades y el
    producto desaparece de la lista del carrito. En **Historial del carrito** sigue apareciendo,
    con `Retiro −N`, `Carrito: N → 0`.

## F. Historial

23. **Historial por producto.** Mantener presionado un producto → **Historial**: solo ese
    producto, del más reciente al más antiguo, con fecha, tipo, cantidad, antes → después y
    quién.
24. **Historial del carrito.** Botón **Historial del carrito**: todos los productos, cada fila con
    el nombre del producto, incluidos los retirados (prueba 22). Del más reciente al más
    antiguo.
25. **Cuadre.** El historial solo registra lo que pasa desde que se instala la versión nueva. El
    stock que ya había en los carritos no tiene movimientos anteriores, así que en esos
    productos la suma no va a cuadrar.
    - **Producto nuevo en el carrito:** usar uno que el carrito no tenga. Enviarlo, venderlo y
      anular una de las ventas. La suma de las cantidades con signo del historial debe dar
      **exacta** la `cantidad_disponible` actual del carrito.
    - **Productos que ya estaban:** revisar que cada movimiento continúe donde terminó el
      anterior: el "antes" de uno es el "después" del previo (leyendo de abajo hacia arriba,
      del más antiguo al más reciente).

## G. Reportes (rama `fix/anuladas-en-reportes`)

26. **Top ganancia extra.** Una venta con ganancia extra alta, anulada: no debe aparecer en
    Corte diario → Top ganancia extra, y el top sigue mostrando 10 filas si hay suficientes
    ventas.
27. **Productos vendidos y por vendedor.** Las ventas anuladas no suman en ninguno de los dos
    reportes.

## H. Después de publicar la regla de la fase 4

28. Repetir 1, 11 y 15. Todo debe funcionar igual.
29. En Reglas → Área de pruebas, como vendedor: cambiar `precio_base_congelado` del stock de su
    carrito → **denegado**.
