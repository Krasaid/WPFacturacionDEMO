# Reglas de Firestore para el blindaje de ventas

Las reglas de producción no están en el repositorio. Este documento trae **solo bloques
nuevos** para pegar en la consola (Firestore → Reglas). No modifique los bloques existentes.

Orden de despliegue al final del documento.

---

## Fase 1: venta idempotente

### Qué cambia en la app

`VentasRepository.crearTicket` recibe un id de venta generado en el teléfono
(`ventaPendienteId`), el mismo en cada reintento. Lo primero que hace la transacción es leer
`ventas/{ventaId}`:

- si **no existe**, registra la venta normalmente;
- si **existe y su `vendedor_id` es el del usuario**, no escribe nada y devuelve éxito.

Así, si la primera confirmación se guardó pero el teléfono no recibió la respuesta, ni el
reintento automático del SDK ni el del vendedor vuelven a descontar el stock.

Si el cobro termina en error de red, la app guarda el id en el teléfono. Antes de dejar
modificar el ticket, o al volver a la pantalla Vender, hace un `get` de `ventas/{ventaId}` al
servidor: si existe, muestra la factura; si no existe, descarta el id; si no hay conexión, no
deja editar. Ese `get` usa la misma regla nueva (cuando la venta no existe) y la regla actual
de lectura de ventas propias (cuando sí existe).

### Por qué hace falta una regla nueva

En el primer intento `ventas/{ventaId}` todavía no existe. Para leer un documento que no
existe, la regla de lectura se evalúa con `resource == null`; una regla del tipo
`resource.data.vendedor_id == request.auth.uid` falla en ese caso y la venta entera quedaría
rechazada con `PERMISSION_DENIED`.

### Bloque nuevo

Agréguelo **dentro** del `match /ventas/{ventaId} { ... }` que ya existe, sin tocar las
líneas que hay ahí:

```
      // Blindaje de ventas (fase 1): permite comprobar que un id de venta aún no existe.
      // No expone datos: solo aplica cuando el documento no existe.
      allow get: if isVendedor() && resource == null;
```

### Qué debe cumplir la regla existente (verifique antes de desplegar)

1. **El vendedor puede leer (`get`) sus propias ventas.** Lo necesita el reintento: cuando la
   venta ya existe, la transacción la lee para confirmar que es suya. Hoy ya debería estar
   permitido, porque "Mis facturas" y el detalle de la factura las leen.
2. **Un ADMIN con carrito asignado** también vende. Si `isVendedor()` solo es verdadero para
   el rol `VENDEDOR`, el admin necesita que su regla actual de lectura de `ventas` cubra también
   documentos inexistentes (por ejemplo `allow read: if isAdmin();`). Si no la tiene, agregue
   `allow get: if isAdmin() && resource == null;` en el mismo bloque.
3. **Los items llevan ids fijos** (`000`, `001`, …) en vez de ids aleatorios. Si la regla
   de `ventas/{ventaId}/items/{itemId}` valida el formato del id, tiene que aceptar estos.

### Anular una venta (sin regla nueva, pero revise)

`anularVenta` ahora:

- devuelve la **suma** de todas las líneas del mismo producto;
- si el producto ya no está en el carrito (fue retirado):
  - **vendedor**: cancela la anulación con "Este producto ya fue retirado del carrito. Pide al
    administrador que anule la venta.";
  - **admin**: devuelve las unidades a `inventario_maestro/{sku}.stock_almacen` en la misma
    transacción.

Esto usa permisos que ya deberían existir: el admin escribe `stock_almacen` (lo mismo que hace
"Retirar"), y el vendedor lee `carritos/{suCarrito}/stock/{sku}` aunque el documento no exista
(la app ya lo hacía antes de este cambio).

---

## Fase 2: historial de movimientos de stock

### Qué escribe la app

`carritos/{carritoId}/movimientos/{movId}`, siempre **dentro de la misma transacción** que
cambia el stock (si la transacción falla, no queda movimiento):

| Campo | Contenido |
|---|---|
| `tipo` | `VENTA`, `ANULACION`, `ENVIO` o `RETIRO` |
| `producto_id`, `nombre_producto` | el producto |
| `cantidad` | unidades movidas (siempre positiva) |
| `antes`, `despues` | `cantidad_disponible` del carrito antes y después |
| `uid`, `nombre` | quién lo hizo (sesión actual) |
| `ref` | id de la venta en `VENTA` y `ANULACION`; `null` en envío y retiro |
| `timestamp` | `serverTimestamp()` |
| `al_almacen` | solo en una `ANULACION` hecha por el admin de un producto ya retirado: `true`, y `antes`/`despues` son de `stock_almacen` |

Quién escribe cada tipo:

- `VENTA`: el vendedor (o el admin con carrito), en `crearTicket`. Uno por producto: si el ticket trae dos líneas del mismo producto, van sumadas.
- `ANULACION`: el vendedor o el admin, en `anularVenta`.
- `ENVIO` y `RETIRO`: el admin, en `transferirStockACarrito` y `retirarStockDeCarrito`.

Ids: en venta y anulación son fijos (`{ventaId}_venta_000`, `{ventaId}_anulacion_000`…). En
envío y retiro, la app genera el id antes de la transacción y lo **lee** al empezarla. Si ya
existe, es un reintento del SDK de un envío o retiro que sí se aplicó, y no hace nada. Esa
lectura la hace el admin, que tiene permiso de lectura.

### Bloque nuevo

Agréguelo **al mismo nivel** que `match /carritos/{carritoId}/stock/{itemId}` (o dentro de
`match /carritos/{carritoId}` como `match /movimientos/{movId}` si así están organizadas
sus reglas):

```
    // Blindaje de ventas (fase 2): historial de movimientos de stock. Solo se crea, nunca se edita.
    match /carritos/{carritoId}/movimientos/{movId} {
      allow read: if isAdmin();
      allow create: if puedeVender()
        && (isAdmin() || getUserData().carrito_activo_id == carritoId)
        && request.resource.data.uid == request.auth.uid
        && request.resource.data.timestamp == request.time
        && request.resource.data.tipo in ['VENTA', 'ANULACION', 'ENVIO', 'RETIRO', 'FUSION'];
      allow update, delete: if false;
    }
```

Qué controla cada condición:

- `puedeVender()`: incluye al ADMIN (confirmado), que crea movimientos al enviar, retirar y anular.
- `isAdmin() || carrito_activo_id == carritoId`: un vendedor solo escribe en el historial de
  **su** carrito actual. La app lo cumple: el vendedor vende en su carrito activo y solo puede
  anular ventas de ese carrito.
- `uid` y `timestamp`: el movimiento dice quién lo hizo y la hora la pone el servidor.
- `tipo`: solo tipos conocidos. `FUSION` queda permitido en la regla, pero la app todavía no
  escribe movimientos de ese tipo.

### Índices

- Historial de un producto: `movimientos (producto_id ASC, timestamp DESC)`, ya en
  `firestore.indexes.json`. Sin él, "Historial" de un producto muestra un error de configuración.
- "Historial del carrito" (todos los productos) ordena solo por `timestamp`: lo resuelve el
  índice automático de un campo, no necesita índice compuesto.

---

## Fase 3: el precio del carrito no cambia sin aviso (sin reglas nuevas)

Al enviar stock a un carrito que ya tiene **unidades** del producto (`cantidad_disponible > 0`)
con otro `precio_base_congelado`, la transacción se corta sin escribir nada y la app pregunta
al admin:

- **Actualizar a $Y**: `precio_base_congelado` y `precio_compra_congelado` pasan a los del
  inventario. La app manda a la transacción el precio que mostró ($Y); si el `precio_base`
  del inventario ya no es ese, la transacción se corta otra vez y se vuelve a preguntar con
  los valores actuales.
- **Mantener $X**: se suman las unidades y el carrito conserva los dos precios.
- **Cancelar**: no se envía nada.

Sin pregunta:

- **Carrito con 0 unidades**: toma los precios del inventario (no hay unidades vendiéndose al
  precio anterior). El costo se conserva solo si el inventario no tiene uno.
- **Mismo precio base**: conserva el costo del carrito (solo lo rellena si falta), igual que
  `actualizarProducto`.

`descuento_max` se sigue copiando del inventario en cada envío.

El movimiento `ENVIO` lleva:

- `precio_cambiado` (true/false) y, si cambió, `precio_anterior` y `precio_nuevo`;
- si cambió el descuento, `descuento_anterior` y `descuento_nuevo`. El historial lo muestra como
  "Descuento máx.: X% → Y%".

La regla de movimientos de la fase 2 no limita los campos, así que no hace falta cambiarla. El
documento de stock que escribe el admin tiene los mismos campos de siempre.

---

## Fase 4: el vendedor solo puede cambiar `cantidad_disponible` (propuesta)

> Esta es la única fase que **modifica una regla existente**, en lugar de agregar un bloque. Va
> contra la regla general del proyecto, así que aplíquela solo si usted lo decide, y al final,
> después de probar la app nueva.

### Por qué

Hoy el vendedor puede actualizar cualquier campo de `carritos/{suCarrito}/stock/{sku}`. Una
app modificada, o un error futuro, podría cambiar `precio_base_congelado` y vender por debajo
del precio base. La venta lo valida en el cliente, pero no en el servidor.

### Verificación en el código (hecha)

Las únicas escrituras del vendedor en el stock del carrito son dos, y las dos cambian solo
`cantidad_disponible`:

| Dónde | Qué escribe |
|---|---|
| `VentasRepository.crearTicket` | `transaction.update(stock, "cantidad_disponible", despues)` |
| `VentasRepository.anularVenta` | `transaction.update(stock, "cantidad_disponible", actual + cantidad)` |

Las demás escrituras al stock del carrito son del admin y no las afecta esta regla:

- `transferirStockACarrito`: `set` del documento completo;
- `retirarStockDeCarrito`: `delete`;
- `propagarCostoACarritos`: `update` de `precio_compra_congelado`.

La versión anterior de la app (la que está hoy en los teléfonos) escribe lo mismo en venta y
anulación, así que la regla tampoco rompe a quien no haya actualizado.

### Qué podría romperla

1. **Que la regla nueva conviva con la vieja.** En Firestore, varias reglas `allow update` se
   combinan con OR: si la regla actual del vendedor sigue ahí, la nueva no restringe nada. Hay
   que **reemplazar** la condición del vendedor, no agregar otra.
2. **Que la regla actual mezcle admin y vendedor en una sola expresión.** En ese caso, conserve
   la rama del admin tal cual (`isAdmin() || ...`). El admin escribe precios al enviar stock.
3. **Un admin con carrito que vende o anula** pasa por `isAdmin()`, no por la rama del
   vendedor. No le afecta.
4. **Cambios futuros.** Si algún día la venta escribe otro campo del stock (por ejemplo un
   `ultima_venta`), hay que agregarlo a `hasOnly([...])`.

### Regla propuesta

Dentro de `match /carritos/{carritoId}/stock/{itemId}`, reemplace **solo la condición de
`update` del vendedor**. Mantenga su condición actual de vendedor (la que hoy limita al
vendedor a su carrito) y agréguele las líneas marcadas:

```
      allow update: if isAdmin()
        || (<condición actual del vendedor>
            // Fase 4: el vendedor solo mueve unidades, nunca precios ni otros campos
            && request.resource.data.diff(resource.data).affectedKeys().hasOnly(['cantidad_disponible'])
            && request.resource.data.cantidad_disponible is int
            && request.resource.data.cantidad_disponible >= 0);
```

`is int` y `>= 0` son opcionales, pero la app ya los cumple (escribe enteros y nunca deja el
stock negativo) y cierran la puerta a un stock negativo escrito a mano.

### Cómo probarla antes de publicar

En la consola, **Reglas → Área de pruebas**, con un usuario vendedor sobre
`carritos/{suCarrito}/stock/{sku}`:

- `update` que cambia solo `cantidad_disponible` de 10 a 9 → **permitido**;
- `update` que cambia `precio_base_congelado` → **denegado**;
- `update` que deja `cantidad_disponible` en -1 → **denegado**.

Después, en el teléfono: vender, anular y enviar stock como admin (ver la lista de pruebas).

---

## Orden de despliegue

1. Pegar en la consola las reglas nuevas de las fases 1 y 2 (bloques nuevos, sin tocar los
   existentes).
2. Desplegar los índices: `firebase deploy --only firestore:indexes`. Espere a que el índice de
   `movimientos` diga "Habilitado" en la consola.
3. Instalar la app nueva y hacer la lista de pruebas en el teléfono.
4. Al final, después de probar, reemplazar la condición del vendedor con la regla de la fase 4,
   probarla en el Área de pruebas y repetir vender y anular en el teléfono.

La regla de la fase 1 **debe estar publicada antes** de instalar la app nueva: sin ella, la
primera lectura de cada venta falla y ningún vendedor puede cobrar. Publicarla antes no afecta
a la versión actual de la app, que no hace esa lectura. Lo mismo con la de la fase 2: sin ella,
toda venta, anulación, envío y retiro de la app nueva falla, porque escriben el movimiento en
la misma transacción.
