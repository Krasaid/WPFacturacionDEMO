# Reglas de la bitácora del inventario maestro

Desde la v2, cada cambio de `stock_almacen` escribe un documento en
`inventario_maestro/{id}/movimientos/{movId}`, en la misma transacción que el cambio.

## Publicar antes de instalar la v2

Agregar este bloque en la consola de Firestore, dentro de `match /databases/{database}/documents`,
**antes de instalar la v2**. Sin él, la app rechaza crear productos, agregar stock, enviar, retirar,
fusionar y anular hacia la bodega. El bloque no modifica ninguna regla existente.

```
match /inventario_maestro/{productoId}/movimientos/{movId} {
  allow read: if isAdmin();
  allow create: if isAdmin()
    && request.resource.data.uid == request.auth.uid
    && request.resource.data.timestamp == request.time
    && request.resource.data.app_version is number
    && request.resource.data.tipo in ['CREACION', 'REACTIVACION', 'AGREGAR', 'ENVIO', 'RETIRO',
                                      'ANULACION', 'FUSION_ENTRADA', 'FUSION_SALIDA'];
  allow update, delete: if false;
}
```

La lectura es necesaria: las transacciones leen el movimiento antes de escribirlo para no aplicar
dos veces un reintento. Un tipo nuevo en `MovimientoMaestro` debe agregarse también a esta lista.

## Tipos

| Punto | Operación | `tipo` | `ref` | `carrito_id` |
|---|---|---|---|---|
| M1 | Crear producto | `CREACION` | vacío | no |
| M2 | Reactivar y agregar stock | `REACTIVACION` | `reactivacion_id` | no |
| M3 | Agregar stock | `AGREGAR` | vacío | no |
| M4 | Enviar a carrito | `ENVIO` | Movimiento del carrito | sí |
| M5 | Retirar de carrito | `RETIRO` | Movimiento del carrito | sí |
| M6 | Anular hacia la bodega | `ANULACION` | Id de la venta | sí |
| M7 | Fusión, el que se queda | `FUSION_ENTRADA` | `fusion_id` | no |
| M8 | Fusión, el duplicado | `FUSION_SALIDA` | `fusion_id` | no |

Campos de todos: `tipo`, `cantidad`, `antes`, `despues`, `uid`, `timestamp`, `app_version` y `ref`.
Si la operación no cambia la bodega (retirar 0 unidades, fusionar un duplicado sin bodega), no se
escribe movimiento. Crear un producto siempre lo escribe, aunque sea con 0 unidades.

## Alcance

- La cadena empieza con la v2: los productos existentes no tienen `CREACION`, y su primer
  movimiento parte del stock que tenían.
- Los movimientos de carrito guardan `app_version` desde la v2. Los anteriores no se actualizan,
  porque las reglas prohíben cambiarlos.
- Un teléfono con la v1 sigue cambiando `stock_almacen` sin bitácora. Por eso conviene instalar la
  v2 en todos los teléfonos el mismo día.
