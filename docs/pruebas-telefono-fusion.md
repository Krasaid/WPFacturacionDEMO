# Pruebas en el teléfono: productos duplicados

Rama `fix/fusionar-duplicados` (se instala después de `fix/blindaje-ventas`).

## Preparación

- Reglas del blindaje de ventas publicadas (la regla de `movimientos` ya permite `FUSION`).
- Índices desplegados con `firebase deploy --only firestore:indexes`. La exención de
  `items.producto_id` debe estar "Habilitada": sin ella, "Ventas" sale como "no se pudieron
  contar".
- Ideal: un teléfono con el **admin** y otro con un **vendedor** del Carrito A.
- Firestore Console abierta para revisar `inventario_maestro`, `carritos/*/stock`,
  `carritos/*/movimientos` y `catalogo_publico`.

Anote en cada prueba ✅ / ❌ y, si falla, qué mensaje apareció. Los productos de prueba **no
se pueden borrar** (la app nunca borra productos): al final quedan inactivos.

### Productos de prueba (creados a propósito)

| Código | Nombre | Precio base | Compra | Bodega |
|---|---|---|---|---|
| `PRZ-1` | Prueba Audífono Zeta | 10.00 | 6.00 | 5 |
| `PRZ-2` | prueba audifonos zeta | 12.00 | 7.00 | 5 |

1. Crear `PRZ-1` normalmente.
2. Crear `PRZ-2`. **Debe aparecer "Ya hay productos parecidos"** con `PRZ-1` (prueba de la
   fase 4). Tocar **"Es un producto distinto"** → **Crear producto**. Queda creado, pero marcado
   como distinto de `PRZ-1`.
3. Revisar duplicados → filtro **Descartados**: aparece el grupo `PRZ-1` / `PRZ-2` como
   "Marcados como productos distintos". Tocar **Volver a revisar**. Desde ahora aparece en
   "Para revisar" (prueba de la fase 3).
4. Enviar stock:
   - `PRZ-1` → Carrito A: 2 unidades.
   - `PRZ-2` → Carrito A: 2 unidades.
   - `PRZ-2` → Carrito B: 2 unidades (Carrito B **no** tiene `PRZ-1`).
5. Con el vendedor del Carrito A: vender 1 unidad de `PRZ-2` (le queda 1 en el carrito: si
   quedara en 0, la fusión no preguntaría precio en ese carrito, porque no hay unidades que
   cambien de precio).
6. (Opcional) Publicar `PRZ-2` en el Catálogo web.

## Fase 1: revisión de duplicados

7. **El grupo aparece.** Inventario → **Revisar duplicados**: grupo "Mismo nombre" con
   `PRZ-1` y `PRZ-2`, cada uno con:
   - código y nombre **tal cual** se escribieron (no normalizados);
   - precio base y compra;
   - bodega (`PRZ-1`: 3; `PRZ-2`: 1);
   - carritos (`PRZ-1`: Carrito A (2); `PRZ-2`: Carrito A (1), Carrito B (2));
   - ventas (`PRZ-2`: 1);
   - catálogo ("Publicado en el catálogo web" si hizo el paso 6).
8. **Sugerido.** `PRZ-2` aparece como "Sugerido" (tiene más ventas). Cambiar "Se queda" a
   `PRZ-1`: el botón Fusionar pasa a `PRZ-2`.
9. **Números distintos no se agrupan.** Crear "Prueba Foco 15 Watts" y "Prueba Foco 18 Watts":
   al crear el segundo **no** aparece el aviso de parecidos y en la revisión **no** forman grupo.
10. **Posible duplicado.** Crear "Prueba Parlante Bluetooth" y "Prueba Parlante Bluetoth". En
    la revisión: grupo "Posible duplicado: los nombres difieren en una letra".

## Fase 2: fusionar (`PRZ-2` en `PRZ-1`)

11. **Cancelar no cambia nada.** Con "Se queda" en `PRZ-1`, tocar **Fusionar con el que se
    queda** en `PRZ-2`. En la primera pregunta de precio, tocar **Cancelar**. Revisar en
    Firestore que nada cambió.
12. **Pregunta de precio con los dos en el carrito.** Repetir. Para el Carrito A pregunta
    "$10.00 (el que se queda)" o "$12.00 (el duplicado)". Elegir **$10.00**.
13. **Pregunta de precio sin el que se queda en el carrito.** Para el Carrito B pregunta
    "$12.00 (precio actual en el carrito)" o "$10.00 (precio del inventario del que se
    queda)". Elegir **$12.00 (precio actual en el carrito)**.
14. **Resumen.** Debe decir:
    - Bodega: pasan 1 unidades (3 → 4);
    - Carrito A: pasan 1 unidad (2 → 3), a $10.00;
    - Carrito B: pasan 2 unidades (el que se queda no estaba en este carrito), a $12.00;
    - `PRZ-2` queda inactivo, no se borra;
    - se despublica del catálogo web (si hizo el paso 6);
    - sus ventas anteriores se conservan.
    Tocar **Fusionar**.
15. **Resultado en Firestore:**
    - `inventario_maestro/PRZ-1`: `stock_almacen: 4`;
    - `inventario_maestro/PRZ-2`: `activo: false`, `stock_almacen: 0`, `fusionado_en: "PRZ-1"`,
      `fusionado_el`, `fusion_id`;
    - `carritos/A/stock/PRZ-1`: 3 unidades a $10; `carritos/A/stock/PRZ-2` ya no existe;
    - `carritos/B/stock/PRZ-1`: 2 unidades a **$12** y costo $7 (los del carrito);
      `carritos/B/stock/PRZ-2` ya no existe;
    - `catalogo_publico/PRZ-2`: `activo: false` (si hizo el paso 6).
16. **Historial.** Detalle del Carrito A → **Historial del carrito**: fila "Fusión +1",
    "Carrito: 2 → 3", "Unificado desde: prueba audifonos zeta (PRZ-2)". En el Carrito B:
    "Fusión +2", "Carrito: 0 → 2" y la misma línea de origen.
17. **Vendedor con el duplicado en el ticket.** Antes de otra fusión de prueba, el vendedor
    agrega el duplicado al ticket sin cobrar; el admin fusiona; el vendedor cobra. Debe salir
    "Este producto se unificó con otro. Vuelve a agregarlo al ticket." y no se cobra nada.
18. **Datos que cambian a mitad de camino.** Iniciar la fusión de otro par y dejar abierto el
    resumen. Desde otro teléfono, enviar stock del duplicado a un carrito. Tocar **Fusionar**:
    debe salir "Los datos cambiaron…" y aparecer el resumen nuevo con las unidades actuales.

## Fase 5: reportes (antes de reactivar `PRZ-2`)

19. **Ventas unificadas.** Corte diario → Productos vendidos de hoy: la venta de `PRZ-2` (paso 5)
    aparece en **una sola fila** con el código `PRZ-1` y el nombre "Prueba Audífono Zeta". No
    hay fila separada de `PRZ-2`.
20. **Anuladas.** Anular la venta del paso 5: la fila de `PRZ-1` deja de sumarla.
21. **Fusión en cadena.** Con tres productos de prueba X, Y, Z del mismo nombre, con una venta
    de cada uno: fusionar X en Y y después Y en Z. Productos vendidos muestra todo en la fila de Z.

## Fase 3: eliminar, "no son el mismo" e inactivos

22. **Eliminar duplicado con unidades.** En un grupo, el botón "Eliminar duplicado" de un
    producto con unidades se ve atenuado. Al tocarlo explica que tiene N unidades y que hay que
    fusionarlo. Nada cambia.
23. **Eliminar duplicado sin unidades.** Usar uno de los focos o parlantes de prueba, enviarle 1
    unidad a un carrito y venderla (queda el doc de stock en 0). Eliminar duplicado →
    confirmar. Queda inactivo; su doc de stock en ese carrito desaparece; Historial del
    carrito muestra "Retiro" de 0 unidades.
24. **Eliminar del inventario con unidades.** Menú de un producto con unidades en bodega y en
    un carrito → Eliminar. Debe salir "No se puede dar de baja …: tiene N en bodega, N en
    Carrito X" y la explicación (Fusionar o vender; retirar del carrito no basta). Nada cambia.
25. **Eliminar del inventario sin unidades.** Con un producto en 0 en todos lados: queda
    inactivo.
26. **No son el mismo.** En el grupo de los parlantes, tocar **No son el mismo** → confirmar. El
    grupo desaparece de "Para revisar" y aparece en "Descartados". En Firestore, cada uno tiene
    al otro en `no_duplicado_de`.
27. **Volver a revisar.** En Descartados, **Volver a revisar**: el grupo vuelve a "Para revisar"
    y `no_duplicado_de` queda sin esos ids.
28. **Inactivos.** Inventario → filtro **Inactivos**: `PRZ-2` dice "Fusionado con Prueba Audífono
    Zeta (PRZ-1)"; los eliminados dicen "Eliminado". Los activos no aparecen.
29. **Reactivar.** En `PRZ-2`, menú → **Reactivar**. Vuelve a la lista normal con 0 en bodega (no
    recupera unidades). En Firestore ya no tiene `fusionado_en` y tiene `reactivado_el`.
30. **Reporte después de reactivar.** Una venta nueva de `PRZ-2` aparece en su propia fila en
    Productos vendidos (ya no se suma a `PRZ-1`).

## Fase 4: evitar duplicados nuevos

31. **Agregar stock al existente.** Agregar producto con nombre "PRUEBA AUDIFONO ZETA", stock
    inicial 4. Aparece "Ya hay productos parecidos" con `PRZ-1`. Tocar **Agregar stock a este
    producto**: la cantidad viene en 4. Agregar: `PRZ-1` sube 4 en bodega, el formulario se
    cierra y **no** se crea un producto nuevo.
32. **Cancelar.** Igual que la 31, pero Cancelar: el formulario sigue abierto con los datos y
    se puede volver a guardar.
33. **Es un producto distinto.** Igual, pero **Es un producto distinto** → **Crear producto**:
    se crea, y en la revisión aparece en Descartados con `PRZ-1`, no en "Para revisar".
34. **Parecido eliminado.** Crear un producto con el nombre de uno eliminado en la prueba 25.
    En "Productos dados de baja con nombre parecido" aparece con "Eliminado" y el botón
    **Reactivar y agregar stock**. Agregar 3: el producto vuelve a estar activo con 3 más en
    bodega y no se crea nada nuevo.
35. **Parecido fusionado.** Fusionar de nuevo `PRZ-2` en `PRZ-1` (o usar X de la prueba 21).
    Crear un producto con ese nombre: aparece "Fusionado con … (código)" y el botón **Agregar
    stock a {el que se quedó}**. Con la cadena X → Y → Z, el botón debe ser el de **Z**.

## Limpieza

Los productos de prueba no se borran. Para dejarlos fuera del inventario: fusionar o vender
sus unidades y después **Eliminar** (deben tener 0 en bodega y en carritos). Quedan en
Inventario → Inactivos.
