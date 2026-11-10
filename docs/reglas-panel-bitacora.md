# Reglas e índices del panel de bitácora (v2.1)

El panel "Bitácora de stock" (solo ADMIN) lee las dos bitácoras: la de la bodega
(`inventario_maestro/{id}/movimientos`) y la de cada carrito (`carritos/{c}/movimientos`). No escribe
nada. Sin filtros de producto ni de lugar usa una consulta de grupo sobre todas las subcolecciones
`movimientos`, que trae las dos bitácoras juntas y en orden.

Publicar **antes de instalar la v2.1**. Sin la regla, el panel muestra "No se pudo cargar la bitácora";
sin los índices, la consulta falla en producción (el emulador no los exige).

## Regla nueva (bloque 9 de `firestore.rules`)

Pegar en la consola, al final, después del bloque 8 y antes de las dos llaves que cierran. No cambia
ningún bloque existente:

```
    // ---------------------------------------------------------
    // 9. PANEL DE BITÁCORA (consulta de grupo, solo lectura del ADMIN)
    // ---------------------------------------------------------
    // Junta la bitácora de la bodega y la de los carritos en una sola consulta. Solo agrega lectura:
    // la escritura sigue en los bloques 4.1 y 8.
    match /{path=**}/movimientos/{movId} {
      allow read: if isAdmin();
    }
```

Solo agrega lectura al ADMIN, que ya podía leer las dos bitácoras por los bloques 4.1 y 8. Las reglas
de escritura (`create` con `uid`, `timestamp` y tipo; `update` y `delete` en falso) siguen siendo las
de esos bloques, porque una regla que no dice `create`, `update` ni `delete` no los permite.

Después de publicar, comparar la consola con `firestore.rules` (copiar el texto publicado a un
archivo y `diff` contra el del repositorio).

## Índices nuevos (en `firestore.indexes.json`)

**Opción principal: crearlos a mano en la consola de Firestore, Índices.** Así no se toca ningún
índice que ya exista en producción.

1. **Compuestos**, ámbito **Grupo de colecciones**, colección `movimientos`. Tres índices:

   | Campo 1 | Campo 2 |
   |---|---|
   | `uid` ascendente | `timestamp` descendente |
   | `tipo` ascendente | `timestamp` descendente |
   | `producto_id` ascendente | `timestamp` descendente |

2. **De un solo campo**, agregar una exención para `movimientos` / `timestamp` con el índice
   **descendente** en ámbito **Grupo de colecciones** (dejar los de colección como están).

**Si se usa la CLI**, antes de desplegar comparar lo que hay en producción con el archivo:

```sh
firebase firestore:indexes --project <proyecto> > /tmp/indices-produccion.json
diff <(python3 -m json.tool /tmp/indices-produccion.json) <(python3 -m json.tool firestore.indexes.json)
```

Si producción tiene índices que no están en `firestore.indexes.json`, agregarlos primero al archivo
(o crear los nuevos a mano). Recién con el archivo al día, `firebase deploy --only firestore:indexes`;
si aun así pregunta si borrar índices, responder que **no**. Nunca `firebase deploy` sin `--only`:
publicaría también las reglas.

## Qué consulta usa cada filtro

| Filtro | Consulta |
|---|---|
| Ninguno | grupo `movimientos`, por `timestamp` |
| Usuario | grupo `movimientos` con `uid` |
| Tipo | grupo `movimientos` con `tipo` |
| Producto | su bitácora de bodega + grupo `movimientos` con `producto_id` (solo los de carrito lo tienen) |
| Bodega | grupo `movimientos` con los tipos de bodega; se descartan los de carrito |
| Bodega + producto | la bitácora de bodega del producto |
| Un carrito | la bitácora de ese carrito (con `producto_id` si hay producto) |

Lo que la consulta no filtra (por ejemplo usuario y tipo a la vez) se filtra en el teléfono. Los
movimientos de la bodega no tienen `producto_id`: el producto es el documento padre, y la app lo lee de
la ruta. No hace falta tocar los documentos, que son inmutables.

## Verificar inventario

- **Este producto** (desde el detalle de un movimiento, o con un producto en el filtro): su bitácora
  de bodega y, en cada carrito, sus movimientos y las fusiones en las que fue el duplicado
  (`producto_origen`), más su stock. Lee solo los movimientos de ese producto: sirve para un reclamo
  concreto. Usa índices de un solo campo que Firestore crea solo.
- **Todo el inventario**: toda la bitácora de cada carrito y la de bodega de cada producto activo, de a
  500 documentos. Con el volumen de hoy son unos pocos miles de lecturas, por eso pide confirmación.
