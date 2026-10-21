# Verificación de descuadre de stock en un carrito

Guía para revisar en Firebase Console (Firestore → Datos) un reporte del tipo
"tenía 10, vendí 5 y la app me muestra 1".

## 1. Antes de empezar: anote estos datos

- **ID del carrito** (`carritos/{carritoId}`) del vendedor.
- **ID del producto** (`sku`): es el ID del documento en `inventario_maestro` y en
  `carritos/{carritoId}/stock/{sku}`. No lo normalice: "01" y "1" son productos distintos.
- **Día** de las ventas, en formato `yyyy-MM-dd` (por ejemplo `2026-10-21`). La app guarda
  `fecha` con la hora del teléfono del vendedor.
- **UID del vendedor** (`usuarios/{uid}`, campo `carrito_activo_id` debe ser el carrito).

## 2. Las dos formas en que una venta se descuenta dos veces

El código actual (antes de la Fase 1) permite **dos** patrones distintos. Hay que buscar los dos.

### Patrón A: ticket duplicado (dos documentos en `ventas`)

El vendedor toca **Cobrar**, la venta se guarda en el servidor pero el teléfono recibe un
error, el ticket sigue armado, el botón se reactiva y el vendedor cobra otra vez.

Se ve así: **dos documentos en `ventas`** del mismo carrito y día, con el mismo
`resumen_productos` y el mismo `total_ticket`, y un `timestamp` separado por segundos o
pocos minutos.

### Patrón B: un solo ticket con los productos repetidos dentro (silencioso)

El SDK de Firestore reintenta solo (hasta 5 intentos) cuando la confirmación de la
transacción falla por red (`UNAVAILABLE`, `DEADLINE_EXCEEDED`, etc.). Si el servidor sí
había guardado la venta, el reintento vuelve a leer el stock ya descontado y lo descuenta
otra vez. El documento de la venta se reescribe con el mismo ID, pero cada intento crea
`items` nuevos con IDs aleatorios.

Se ve así: **un solo documento en `ventas`**, pero su subcolección `items` tiene **el doble
de líneas** de las que dice `resumen_productos` (por ejemplo `resumen_productos` dice
"Audífonos (x5)" y en `items` hay dos documentos de Audífonos con `cantidad: 5`). La suma de
`subtotal` de los `items` es mayor que `total_ticket`.

Este patrón **no aparece** en la lista de facturas como dos tickets, por eso es fácil pasarlo
por alto. Si las reglas de Firestore no dejan sobrescribir una venta existente, el reintento
del SDK falla con `PERMISSION_DENIED`, el vendedor ve un error y cae en el patrón A.

## 3. Encontrar tickets duplicados de ese carrito y día (patrón A)

1. Firestore Console → **Datos** → colección `ventas`.
2. Use **Filtrar** (o el **Query builder** en la vista de panel) con:
   - `carrito_id` `==` `{carritoId}`
   - `fecha` `==` `{yyyy-MM-dd}`
3. Ordene por `timestamp` ascendente si el constructor de consultas lo permite. Si pide un
   índice, quite el orden y ordene a mano por la hora de cada documento.
4. Revise los documentos uno por uno y anote en una tabla:

   | ID de venta | timestamp | resumen_productos | total_ticket | anulada |
   |---|---|---|---|---|

5. Un duplicado probable es un par con **el mismo `resumen_productos` y `total_ticket`**,
   `anulada: false` en los dos y una diferencia de segundos o pocos minutos en `timestamp`.
   Confírmelo con el vendedor: ¿cobró dos veces lo mismo al mismo cliente? Dos clientes
   distintos pueden comprar lo mismo; la diferencia de tiempo y lo que recuerde el vendedor
   deciden.

## 4. Encontrar items repetidos dentro de un ticket (patrón B)

Para cada venta de la tabla anterior que tenga el producto afectado:

1. Abra `ventas/{ventaId}` → subcolección `items`.
2. Cuente cuántos documentos tienen `producto_id == {sku}`.
   - Si `resumen_productos` menciona el producto **una vez** y hay **dos o más** items de ese
     `producto_id` con la misma `cantidad`, es el patrón B.
3. Compare también: suma de `subtotal` de todos los items contra `total_ticket` de la venta.
   Si la suma es un múltiplo de `total_ticket` (el doble, el triple), es el patrón B.

## 5. Sumar las unidades vendidas de un producto, excluyendo anuladas

Cuenta correcta: **solo ventas con `anulada: false`**, y por cada venta, la cantidad
del producto **según `resumen_productos` o una sola vez por línea real** (no sume items
duplicados del patrón B como si fueran ventas).

Opción rápida (Query builder en modo **Grupo de colecciones** `items`):

1. Grupo de colecciones `items` con:
   - `carrito_id` `==` `{carritoId}`
   - `fecha` `==` `{yyyy-MM-dd}`
   - `producto_id` `==` `{sku}`
2. Anote `ticket_id` y `cantidad` de cada resultado.
3. Los `items` **no** tienen campo `anulada`. Para cada `ticket_id` abra `ventas/{ticket_id}`
   y descarte las filas cuyo ticket tenga `anulada: true`.
4. Sume `cantidad` de las filas restantes. Si un mismo `ticket_id` aparece más de una vez
   con el mismo producto, revise el punto 4 (patrón B) antes de sumar.

Si el grupo de colecciones no está disponible en su consola, recorra la lista del punto 3
y abra los `items` de cada venta no anulada.

Comprobación cruzada: el reporte **Productos vendidos** del administrador ya excluye las
ventas anuladas, pero sí suma los items repetidos del patrón B; úselo solo como referencia.

## 6. Cuadrar el stock

```
stock esperado = unidades enviadas al carrito
               − unidades vendidas (sin anuladas, sin duplicados)
```

- `carritos/{carritoId}/stock/{sku}` → `cantidad_disponible` es el stock actual.
- Hoy la app **no guarda historial de envíos** (eso llega en la Fase 2), así que "unidades
  enviadas" sale de lo que recuerde el administrador o de las notas del vendedor.
- Diferencia = stock esperado − `cantidad_disponible`. Si coincide con la cantidad de un
  ticket duplicado (patrón A) o de los items repetidos (patrón B), ese es el descuadre.

Ejemplo con el reporte: 10 enviados, ventas reales de 1 y 4 unidades (= 5 vendidas). Si el
ticket de 4 se cobró dos veces, el stock queda en 10 − 1 − 4 − 4 = **1**.

## 7. Corregir

### Patrón A (ticket duplicado): anular desde la app

1. Elija **cuál** de los dos tickets anular: el que **no** se le entregó impreso al cliente
   (campo `impreso: false`), o el segundo en `timestamp` si los dos están igual.
2. Solo se pueden anular ventas **del mismo día** (fecha del teléfono).
   - **Vendedor**: Mis facturas → abrir el ticket → **Anular**. Solo funciona si el ticket es
     de su carrito actual.
   - **Administrador**: Corte diario → Resumen del día (o Historial) → abrir el ticket →
     **Anular**. Puede anular cualquier venta del día.
3. Anular marca `anulada: true` y devuelve las unidades del ticket al carrito. Verifique
   después `cantidad_disponible` en `carritos/{carritoId}/stock/{sku}`.
4. Si la venta es de un día anterior, la app no deja anularla. No la edite a mano en la
   consola; pídame la corrección y la hacemos con un ajuste documentado.

### Patrón B (items repetidos dentro de un ticket): no anular

**No anule** ese ticket para corregirlo: el cliente sí pagó la venta y anularla borraría una
venta real de los reportes. Además, en la versión actual de la app anular devuelve solo la
cantidad de **una** de las líneas repetidas, así que no arregla el descuadre. (Desde la
versión con el blindaje de ventas, anular devuelve la suma de todas las líneas, pero
igual borraría la venta real.)

La corrección es un ajuste de stock: el administrador envía al carrito las unidades que
faltan desde el inventario. Anote el ID de la venta y la cantidad para que el reporte de
ventas también se corrija (los items repetidos inflan **Productos vendidos**).

### Si el stock fue retirado del carrito

Si el administrador usó **Retirar** sobre ese producto y después se anula una venta, en la
versión actual de la app las unidades de la venta anulada **no vuelven a ningún lado**: el
documento de stock ya no existe y la anulación lo salta sin aviso. Revise esto antes de anular
ventas de productos que ya se retiraron. Desde la versión con el blindaje de ventas, el
vendedor no puede anular en ese caso y el administrador devuelve las unidades al almacén.

## 8. Precios que "cambian solos"

Cada envío de stock al carrito (desde Inventario → Enviar a carrito, o desde el detalle del
carrito → Transferir) **reemplaza** `precio_base_congelado` y `precio_compra_congelado` del
carrito por los precios actuales de `inventario_maestro`. Si el administrador editó el precio
en el inventario y después envió más unidades, todas las unidades del carrito (las viejas
también) pasan al precio nuevo. Para confirmarlo, compare `precio_base_congelado` del carrito
con `precio_base` del maestro y con `precio_base_unitario` de los `items` de ventas
anteriores: si cambió justo después de un envío, es esto.

Desde la versión con el blindaje de ventas, si el carrito ya tiene el producto a otro precio,
el envío pregunta al administrador si actualiza el precio del carrito o lo conserva, y el
historial del carrito marca los envíos que cambiaron el precio.
