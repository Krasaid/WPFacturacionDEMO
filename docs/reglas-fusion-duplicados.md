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
| `count()` de `collectionGroup("items")` con `producto_id == X`, límite 500 | número de líneas de venta del producto |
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

### Qué podría romperla

- Si hoy algún usuario que **no** es admin crea o edita productos (por ejemplo, un rol que no
  existe en la app), dejará de poder hacerlo.
- Si la regla actual de `inventario_maestro` tiene validaciones de campos (tipos, rangos),
  esta versión las quita. Si existen, conviene conservarlas dentro de `create, update`.
