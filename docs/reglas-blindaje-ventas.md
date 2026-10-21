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

## Orden de despliegue

1. Pegar en la consola las reglas nuevas de las fases 1 y 2.
2. Desplegar los índices: `firebase deploy --only firestore:indexes`.
3. Instalar la app nueva y probar.
4. Al final, después de probar, la regla de la fase 4.

La regla de la fase 1 **debe estar publicada antes** de instalar la app nueva: sin ella, la
primera lectura de cada venta falla y ningún vendedor puede cobrar. Publicarla antes no
afecta a la versión actual de la app, que no hace esa lectura.
