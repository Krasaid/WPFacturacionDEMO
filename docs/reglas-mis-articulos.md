# Reglas e índices para "Mis artículos"

Rama `feature/mis-articulos` (se fusiona después de `fix/fusionar-duplicados`). Las reglas de
producción no están en el repositorio: este documento dice qué pegar en la consola y qué
índices desplegar. No se desplegó nada.

---

## Fase 1: datos (sin pantalla)

### Qué lee el vendedor

| Lectura | Para qué | Período |
|---|---|---|
| `collectionGroup("items")` con `vendedor_id == uid` y `fecha` en un rango | artículos por producto | Hoy, un día, Mes |
| `ventas` con `vendedor_id == uid`, `anulada == true` y `timestamp` en el rango (un día de margen a cada lado) | descartar los items de ventas anuladas | Hoy, un día, Mes |
| `inventario_maestro` con `activo == false` | unir los productos fusionados con el que se quedó (se guarda en memoria 5 minutos) | Hoy, un día, Mes |
| agregación `count()`, `sum(total_ticket)`, `sum(ganancia_vendedor_total)` sobre `ventas` con `vendedor_id == uid`, `anulada == false` y `timestamp` en el mes | tickets, total y ganancia del mes | Año |
| agregación `sum(cantidad)` sobre `collectionGroup("items")` con `vendedor_id == uid` y `fecha` en el mes | artículos del mes | Año |
| `ventas` anuladas del mes (lista) y `sum(cantidad)` de `ventas/{id}/items` de cada una | restar los artículos de ventas anuladas | Año |

Todas filtran por el propio vendedor, igual que "Mis ventas", así que no necesitan reglas
nuevas:

- `ventas` con `vendedor_id == uid`: la misma consulta de "Mis ventas".
- `items` como grupo de colecciones con `vendedor_id == uid`: la misma de "Mis ventas".
- `ventas/{id}/items` de una venta propia: la misma lectura del detalle de la factura.
- `inventario_maestro`: lo puede leer cualquier usuario autenticado (confirmado).

Las agregaciones (`count`, `sum`) usan el mismo permiso `list` que una consulta normal.

### Índices nuevos (en `firestore.indexes.json`, sin desplegar)

| Colección | Campos | Consulta |
|---|---|---|
| `ventas` | `vendedor_id` ↑, `anulada` ↑, `timestamp` ↑ | lista de ventas anuladas (Hoy, Mes y Año) y `count()` del Año |
| `ventas` | `vendedor_id` ↑, `anulada` ↑, `timestamp` ↑, `ganancia_vendedor_total` ↑, `total_ticket` ↑ | `sum()` de total y ganancia del Año |
| `items` (grupo de colecciones) | `vendedor_id` ↑, `fecha` ↑, `cantidad` ↑ | `sum(cantidad)` del Año |

Los índices con los campos sumados siguen la forma de los que ya existen en el archivo para
las agregaciones del corte. Si al probar Firestore pide un índice distinto (con `Config.DEBUG`,
`ErroresFirestore` escribe el error en Logcat como "Falta un índice", con los campos que pide),
**no se crea desde el enlace del error**: se copia esa definición a `firestore.indexes.json` y se
despliega con `firebase deploy --only firestore:indexes`. Así el archivo y la consola no se
separan.

La lista de items de Hoy y Mes usa el índice que ya existe (`vendedor_id` + `fecha`).

### Caché local

`filesDir/mis_articulos/{uid}.json`: resumen por producto de cada **día cerrado** y totales de
cada **mes cerrado**. No sale del teléfono y no necesita reglas. Hoy y el mes en curso siempre
se piden al servidor.

---

## Fase 3: corte de artículos del día

### Regla (cambia el bloque de movimientos)

En `match /carritos/{carritoId}/movimientos/{movId}`, reemplazar `allow read: if isAdmin();` por:

```
      allow read: if isAdmin()
        || (isVendedor() && getUserData().carrito_activo_id == carritoId);
```

El vendedor solo lee los movimientos de su carrito actual. `create`, `update` y `delete` no cambian.

### Consulta e índice

`carritos/{carritoActivo}/movimientos` con `timestamp` en el día (El Salvador), ordenado por
`timestamp`, y si es hoy `carritos/{carritoActivo}/stock`. El rango y el orden son sobre el mismo
campo, así que lo resuelve el índice automático de un campo: **no hace falta índice compuesto**.
