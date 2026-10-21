# Reglas e índices para fusionar productos duplicados

Las reglas de producción no están en el repositorio. Este documento trae lo que hay que pegar
en la consola (Firestore → Reglas) y desplegar (índices) para la rama
`fix/fusionar-duplicados`. Se fusiona **después** de `fix/blindaje-ventas`, así que asume que
las reglas de `docs/reglas-blindaje-ventas.md` ya están publicadas.

---

## Fase 1: revisión de duplicados (solo lectura)

### Qué lee la app (solo el admin)

| Lectura | Para qué |
|---|---|
| `inventario_maestro` con `activo == true` | productos a comparar (incluye `no_duplicado_de`) |
| `carritos` y `carritos/{id}/stock` con `whereIn(__name__, [...])` | unidades de cada producto en cada carrito |
| agregación `count()` de `collectionGroup("items")` con `producto_id == X` | número exacto de líneas de venta del producto (no descarga documentos) |
| `catalogo_publico/{X}` | si está publicado (`activo == true`) |

No escribe nada. Las reglas actuales ya permiten estas lecturas al admin (los reportes ya
consultan `items` como grupo de colecciones y el panel del catálogo ya lee `catalogo_publico`).

### Índice nuevo (en `firestore.indexes.json`, sin desplegar)

El conteo de ventas filtra `items` como **grupo de colecciones** por `producto_id`. Firestore
no mantiene por defecto los índices de un campo con alcance de grupo de colecciones, así que
se agregó una excepción de campo (`fieldOverrides`) para `items.producto_id` con
`COLLECTION_GROUP` ascendente (más los tres índices de colección que Firestore crea por
defecto, para no perderlos al desplegar).

Sin ese índice, la revisión funciona igual, pero cada producto muestra "Ventas: no se pudieron
contar" y la sugerencia de cuál se queda usa solo el stock.

---

## Fase 2: fusionar (sin reglas nuevas)

### Qué escribe la app (solo el admin, en una sola transacción)

| Documento | Escritura |
|---|---|
| `inventario_maestro/{seQueda}` | `update` de `stock_almacen` (+ el del duplicado) |
| `inventario_maestro/{duplicado}` | `update`: `stock_almacen: 0`, `activo: false`, `fusionado_en`, `fusionado_el` (`serverTimestamp`), `fusion_id` |
| `carritos/{c}/stock/{seQueda}` | `update` (cantidad y precios) o `set` si no existía |
| `carritos/{c}/stock/{duplicado}` | `delete` |
| `carritos/{c}/movimientos/{operacion}_fusion_{c}` | `create`, tipo `FUSION`, con `producto_origen` y `nombre_origen` |

Después de la transacción, si el duplicado estaba publicado: `catalogo_publico/{duplicado}`
`update` de `activo: false` (el mismo `despublicar` del panel del catálogo).

El **vendedor** solo agrega una lectura: si cobra un producto cuyo stock ya no existe en su
carrito, `crearTicket` lee `inventario_maestro/{id}` para saber si fue fusionado y mostrar
"Este producto se unificó con otro. Vuelve a agregarlo al ticket."

### Por qué no hacen falta reglas nuevas

- `inventario_maestro`: el admin ya tiene `write` (y con la regla nueva, `create, update`). La
  fusión nunca usa `delete` en `inventario_maestro`. El vendedor ya tiene `read`.
- `carritos/{c}/stock`: el admin ya puede crear, editar y borrar (lo hacen enviar y retirar).
- `carritos/{c}/movimientos`: la regla del blindaje ya permite `FUSION` y el admin pasa por
  `isAdmin()`. `uid` y `timestamp` se escriben igual que en los demás movimientos.
- `catalogo_publico`: el admin ya despublica desde el panel del catálogo.

### Precios en cada carrito

- Los dos están en el carrito con unidades del duplicado y distinto `precio_base_congelado`:
  el admin elige el precio del que se queda o el del duplicado (con su costo).
- El que se queda **no** está en el carrito y su `precio_base` de inventario es distinto del
  precio congelado del duplicado: el admin elige "precio actual en el carrito" (se conservan
  `precio_base_congelado` y `precio_compra_congelado` del duplicado) o "precio del inventario
  del que se queda".
- Precios iguales, o el duplicado sin unidades en ese carrito: no se pregunta.

### Reintentos y cambios a mitad de camino

- El id de operación se genera antes de la transacción y se guarda en `fusion_id` del
  duplicado. Si un reintento del SDK lo encuentra, la fusión ya se aplicó y no se repite.
- La transacción vuelve a leer los dos productos y el stock de **todos** los carritos. Si el
  duplicado apareció en otro carrito, cambió de cantidad, cambió su bodega, o un precio ya no
  es el que el admin eligió, no escribe nada y la app arma el resumen de nuevo.

---

## Fase 3: eliminar, "no son el mismo" e inactivos (sin reglas nuevas)

Todo lo escribe el admin. En `inventario_maestro` solo hay `update`, nunca `delete`.

| Acción | Escritura |
|---|---|
| Dar de baja (Eliminar del inventario y Eliminar duplicado de la revisión: la misma transacción) | comprueba 0 en bodega y 0 en todos los carritos; si hay unidades, no escribe y dice dónde están. Si no: `inventario_maestro` `update` con `activo: false`, `eliminado_el`, `eliminacion_id`; en cada carrito donde el producto tiene un doc de stock en 0, `delete` de ese doc y `create` de un movimiento `RETIRO` de 0 unidades (id `{operacion}_baja_{carrito}`) |
| No son el mismo | lote: en cada producto del grupo, `no_duplicado_de` con `arrayUnion` de los demás ids |
| Volver a revisar (Descartados) | lote: en cada producto del grupo, `no_duplicado_de` con `arrayRemove` de los demás ids |
| Reactivar (Inventario → Inactivos) | `activo: true`, `reactivado_el`, y borra los campos `fusionado_en`, `fusionado_el` y `eliminado_el` |

El `delete` del doc de stock en 0 y el movimiento `RETIRO` usan permisos que el admin ya tiene
(los mismos de "Retirar" en el detalle del carrito).

Lectura nueva: el filtro "Inactivos" escucha `inventario_maestro` con `activo == false`. Es una
igualdad de un solo campo, así que no necesita índice compuesto.

---

## Fase 4: evitar duplicados nuevos (sin reglas nuevas)

Al crear un producto, la app lee los productos activos (como antes) y los compara con
`DetectorDuplicados.parecidos`, la misma comparación de la revisión.

| Acción | Escritura |
|---|---|
| Agregar stock a este producto | `inventario_maestro/{existente}` `update` de `stock_almacen` con `increment` (el mismo "Agregar stock a bodega" del inventario). No se crea nada. |
| Es un producto distinto | `create` del producto nuevo (como antes) y después un lote: `no_duplicado_de` con `arrayUnion` en el nuevo (ids de los parecidos) y en cada parecido (id del nuevo) |
| Reactivar y agregar stock (parecido **eliminado**) | transacción: `activo: true`, borra `eliminado_el`, `reactivado_el`, `reactivacion_id` y `stock_almacen` + la cantidad. No se permite si el producto fue fusionado |
| Agregar stock a {el que se quedó} (parecido **fusionado**) | el mismo `increment` de `stock_almacen`, sobre el producto activo al final de la cadena de `fusionado_en` |

También lee `inventario_maestro` con `activo == false` (los dados de baja) para mostrarlos en
"Productos dados de baja con nombre parecido". Todo lo hace el admin y ya está permitido.

---

## Fase 5: reportes (sin reglas nuevas)

"Productos vendidos" lee además `inventario_maestro` con `activo == false` (para saber qué
productos se fusionaron y con cuál) y, si en el rango se vendió algún fusionado, el nombre
actual de los productos que se quedaron (`whereIn(__name__, [...])`). Solo lecturas, ya
permitidas a cualquier usuario autenticado. Si esas lecturas fallan, el reporte sale igual,
con los productos sin unificar.

---

## Regla de `inventario_maestro` (reemplaza el bloque actual)

> Igual que la fase 4 del blindaje, esto **modifica un bloque existente**. Va contra la regla
> general del proyecto, así que aplíquelo solo si usted lo decide.

```
    match /inventario_maestro/{productoId} {
      allow read: if request.auth != null;
      allow create, update: if isAdmin();
      allow delete: if false;
    }
```

### Verificación en el código (hecha)

- **Nada borra documentos de `inventario_maestro`.** La única llamada a `delete` de toda la app
  es `transaction.delete(refStockCarrito)` en `InventarioRepository.retirarStockDeCarrito`,
  que borra el stock de un **carrito**. "Eliminar producto" es `update(activo: false)`.
- **Solo el admin escribe en `inventario_maestro`:**
  - `crearProducto` (crea), `actualizarProducto`, `eliminarProducto` y `agregarStockAlmacen`;
  - `transferirStockACarrito` y `retirarStockDeCarrito` (`stock_almacen`);
  - `anularVenta` devuelve unidades a `stock_almacen` **solo por la rama del admin**. Un
    vendedor que intenta anular un producto retirado recibe un error antes de cualquier
    escritura.
- **El vendedor solo lee** `inventario_maestro`, y la nueva regla `allow read: if request.auth != null` lo
  permite.

### Qué cambia respecto a la regla actual (resuelto)

El bloque actual solo tiene `allow read` y `allow write: if isAdmin()`, sin validaciones de
campos (confirmado). Reemplazarlo no pierde nada: la única diferencia es que `delete` pasa a
estar prohibido también para el admin.
