# Auditoría de stock: WP Facturación

**Fecha:** 2026-11-06. **Código:** `main` en `310881f` y su historial (56 revisiones locales, sin `git fetch`). **Tipo:** solo lectura.

Las rutas parten de `app/src/main/java/com/nexbytes/wpfacturaciondemo/`. `609f09c:ruta:63` es una línea de esa revisión antigua; sin prefijo, es la versión actual.

---

## 1. Resumen ejecutivo

**Sí existe.** "Agregar producto" con un código ya existente reemplazaba `stock_almacen` por lo tecleado: da 9 → 1 exacto, solo en el maestro, hasta `6b84bdd` (14-oct-2026).
Hasta el 21-oct, una venta o un envío de 4 unidades también podía aplicarse dos veces y restar 8, y una anulación podía perder unidades.
La versión actual cerró esos caminos; quedan defectos menores, y todo cambio de stock en un carrito deja movimiento.
H1, H5, H6 y H8 quedan descartadas: una venta nunca borra un envío ni se encola con un total local.
**La causa del caso Finder es no concluyente:** no se sabe qué versión tenían los teléfonos ni dónde bajó el stock; la sección 7 lo resuelve con datos.
****
---

## 2. Inventario de escrituras

"Total en tx" significa que el valor se calcula con una lectura hecha dentro de la misma transacción. Ese total es seguro frente a escrituras concurrentes (ver H1).

### 2.1 `cantidad_disponible` (carrito)

| # | Archivo:línea | Pantalla / flujo | Rol | Atómico | Valor escrito | Movimiento en la misma tx |
|---|---|---|---|---|---|---|
| C1 | `vendedor/VentasRepository.java:178` | Vender → Cobrar | VENDEDOR, o ADMIN con carrito (`admin/AdminHomeActivity.java:82`) | Tx | Total en tx | Sí, `VENTA` (:179) |
| C2 | `vendedor/VentasRepository.java:334` | Factura → Anular | VENDEDOR / ADMIN | Tx | Total en tx | Sí, `ANULACION` (:346) |
| C3 | `inventario/InventarioRepository.java:423` (valor :421) | Inventario → Enviar a carrito; Detalle carrito → + | ADMIN | Tx | `set` del doc completo, total en tx; crea el doc si falta | Sí, `ENVIO` (:436) |
| C4 | `inventario/InventarioRepository.java:499` | Detalle carrito → Retirar | ADMIN | Tx | `delete` del doc | Sí, `RETIRO` (:500) |
| C5 | `inventario/InventarioRepository.java:304` | Eliminar producto, docs en 0 | ADMIN | Tx | `delete` del doc | Sí, `RETIRO` de 0 (:305) |
| C6 | `inventario/FusionRepository.java:185` (valor :183) | Fusionar, si el que se queda no está en el carrito | ADMIN | Tx | `set`, crea el doc; total en tx | Sí, `FUSION` (:206) |
| C7 | `inventario/FusionRepository.java:191` (valor :188) | Fusionar, si ya está en el carrito | ADMIN | Tx | Total en tx | Sí, `FUSION` (:206) |
| C8 | `inventario/FusionRepository.java:193` | Fusionar, stock del duplicado | ADMIN | Tx | `delete` del doc | Sí; `FUSION` va en el producto que se queda |

### 2.2 `stock_almacen` (maestro)

| # | Archivo:línea | Pantalla / flujo | Rol | Atómico | Valor escrito | Movimiento en la misma tx |
|---|---|---|---|---|---|---|
| M1 | `inventario/InventarioRepository.java:169` (valor :155) | Agregar producto | ADMIN | Tx; solo si el doc no existe | Total tecleado | **No** |
| M2 | `inventario/InventarioRepository.java:125` (valor :124) | Reactivar y agregar stock | ADMIN | Tx, idempotente | Total en tx | **No** |
| M3 | `inventario/InventarioRepository.java:324` | Agregar stock | ADMIN | Un `update`, sin tx | **Delta** (`increment`) | **No** |
| M4 | `inventario/InventarioRepository.java:414` | Enviar a carrito | ADMIN | Tx | Total en tx | Parcial: `ENVIO` describe el carrito |
| M5 | `inventario/InventarioRepository.java:496` | Retirar | ADMIN | Tx | Total en tx | Parcial: `RETIRO` describe el carrito |
| M6 | `vendedor/VentasRepository.java:341` | Anular, si el producto ya no está en el carrito | Solo ADMIN | Tx | Total en tx | Sí: `ANULACION` con `al_almacen:true` |
| M7 | `inventario/FusionRepository.java:164` | Fusionar, el que se queda | ADMIN | Tx | Total en tx | **No** para la bodega |
| M8 | `inventario/FusionRepository.java:171` (valor :166) | Fusionar, duplicado | ADMIN | Tx | **0 absoluto** | **No** |

No se usa `SetOptions.merge` en stock ni `WriteBatch` con cantidades. Los batch de `DuplicadosRepository` y `GestionUsuariosRepository` no tocan estos campos. `CatalogoPublicador` solo escribe en `catalogo_publico`.

**Barrido del historial:** busqué ambos campos en las 56 revisiones y descarté las lecturas. Quedan 16 formas de escritura: todas son variantes de las anteriores, y ninguna venta está fuera de `runTransaction`.

### 2.3 Riesgos por punto (tarea 2)

`—` significa que no hay riesgo con evidencia. `F#` remite al hallazgo de la sección 4. El asterisco indica que solo aplica a versiones antiguas.

| Punto | a. RMW | b. Offline | c. Reintento | d. Doble envío | e. IDs | f. Ciclo de vida | g. Baja sin venta / no devuelve | h. Destino equivocado | i. Total por delta |
|---|---|---|---|---|---|---|---|---|---|
| C1 Venta | — | — | F2* | F12 | — | — | — | F10 | — |
| C2 Anular | F13 | F13 | — | — | — | — | F4*, F5, F13 | F5 | — |
| C3, M4 Envío | — | — | F3*, F8 | F8 | — | — | — | F7, F10 | — |
| C4, M5 Retiro | — | — | — | — | — | — | F6 | — | — |
| C5 Baja en 0 | — | — | — | — | — | — | — | — | — |
| C6, C7, C8 Fusión | — | — | — | — | — | — | — | — | — |
| M1 Crear | — | F1* | — | — | — | — | — | F1* | F1* |
| M2 Reactivar + stock | — | — | — | — | — | — | — | — | — |
| M3 Agregar stock | — | F14 | — | F14 | — | — | — | — | — |
| M6 Anular a bodega | — | — | — | — | — | — | F5 | F5 | — |
| M7, M8 Fusión bodega | — | — | — | — | — | — | — | — | — |

Evidencia general por riesgo:

- **a.** Los valores en memoria solo validan o se muestran (`VenderFragment.java:188`, `EnviarACarritoDialogFragment.java:83`, `TransferirStockDialogFragment.java:90`, `DetalleCarritoFragment.java:99`).
- **b.** La persistencia está activa por defecto: la app no configura `FirebaseFirestoreSettings` y el SDK fija `persistenceEnabled = true`. `Source.CACHE` no se usa. `runTransaction` necesita red: `Transaction.lookup` lee del backend. Los listeners muestran caché sin avisar (F9).
- **c.** `TransactionRunner.java` reintenta hasta 5 veces ante `ABORTED`, `ALREADY_EXISTS`, `FAILED_PRECONDITION` y códigos no permanentes, aunque el commit haya llegado al servidor. Ninguna venta o movimiento se escribe fuera de la transacción del stock.
- **d.** Cobrar usa `procesando` (`VenderFragment.java:433`, `:442`). Enviar y Transferir usan `setEnabled(false)` (`:88`, `:96`). Guardar producto también (`AgregarProductoActivity.java:158`). Retirar y Anular son seguros al repetirse.
- **e.** Los IDs salen de `doc.getId()` y vuelven sin tocarse. Los `parseLong` procesan cantidades. `normalizar()` solo filtra búsquedas (`VenderFragment.java:137`, `InventarioFragment.java:179`). El único `.trim()` sobre un código está en la creación (`AgregarProductoActivity.java:193`). `parseInt` solo numera carritos nuevos (`CarritosRepository.java:30`).
- **f.** Los 8 `addSnapshotListener` solo leen. `onResume` y `onCreateView` solo leen. El manifiesto no declara `configChanges`: al rotar se pierde el ticket, pero no se escribe nada.
- **g.** Editar producto no toca stock: el campo se oculta (`AgregarProductoActivity.java:93`) y `actualizarProducto` no lo incluye. Eliminar exige 0 unidades.
- **h.** La app no deja stock negativo (`VentasRepository.java:100`, `InventarioRepository.java:387`, `AgregarProductoActivity.java:201`).
- **i.** "Agregar stock" siempre usó `increment`. El único total tecleado es "Stock inicial".

### 2.4 Historial de las líneas (tarea 6)

"Introducida" sale de `git log -S` sobre la expresión; "Última modificación" sale de `git blame -w -M -C`.

| Punto | Línea | Introducida | Última modificación | Qué cambió |
|---|---|---|---|---|
| C1 | `VentasRepository.java:178` | `659d48a` 06-sep | `5829f44` 21-oct | Pasa a sumar por producto y escribir movimiento. Idempotencia desde `7f42391` |
| C2 | `VentasRepository.java:334` | `6b84bdd` 14-oct | `7f42391` 21-oct | Antes no existía anular |
| C3 | `InventarioRepository.java:421`, `:423` | `659d48a` 06-sep | `659d48a` 06-sep | La línea no cambió; el marcador antes de ella es de `5829f44` |
| C4 | `InventarioRepository.java:499` | `659d48a` 06-sep | `659d48a` 06-sep | Movimiento `RETIRO` desde `5829f44` |
| C5 | `InventarioRepository.java:304` | `586c1af` 21-oct | `586c1af` 21-oct | Nuevo |
| C6-C8 | `FusionRepository.java:183-193` | `1534481` 21-oct | `1534481` 21-oct | Nuevo |
| M1 | `InventarioRepository.java:155` | `659d48a` 06-sep | `659d48a` 06-sep | La asignación no cambió |
| M1 | `InventarioRepository.java:169` | `6b84bdd` 14-oct | `6b84bdd` 14-oct | Reemplaza el `.set()` sin comprobación |
| M2 | `InventarioRepository.java:124` | `a36c4ab` 21-oct | `a36c4ab` 21-oct | Nuevo |
| M3 | `InventarioRepository.java:324` | `659d48a` 06-sep | `659d48a` 06-sep | Sin cambios |
| M4 | `InventarioRepository.java:414` | `659d48a` 06-sep | `659d48a` 06-sep | La línea no cambió |
| M5 | `InventarioRepository.java:496` | `659d48a` 06-sep | `659d48a` 06-sep | La línea no cambió |
| M6 | `VentasRepository.java:341` | `7f42391` 21-oct | `7f42391` 21-oct | Nuevo |
| M7, M8 | `FusionRepository.java:164`, `:166` | `1534481` 21-oct | `1534481` 21-oct | Nuevo |

**Para cruzar con los incidentes:**

| Si el incidente fue con un build anterior a... | Era posible |
|---|---|
| `6b84bdd` (14-oct, 14:09) | F1, F2, F3 |
| `7f42391` (21-oct, 10:29) | F2, F3, y F4 desde `6b84bdd` |
| `5829f44` (21-oct, 10:46) | F3; además, sin movimientos |
| Después de `5829f44` | Solo los hallazgos vigentes; todo cambio en un carrito debe tener movimiento |

Son fechas de commit, no de instalación. Entre `bf71eab` (8-sep) y `609f09c` (14-oct) no hay commits, así que git no muestra cuándo se escribió cada cambio dentro de ese período.

---

## 3. Veredicto de las hipótesis

CONFIRMADA significa que el camino existe en el código, no que haya causado el caso Finder.

| Hipótesis | Versión actual | Versiones anteriores | Evidencia |
|---|---|---|---|
| **H1** Reabastecimiento borrado | **DESCARTADA** | **DESCARTADA** | La venta siempre fue transacción. `transaction.get` lee del servidor y cada escritura lleva `Precondition.updateTime` (`core/Transaction.java` del SDK 25.1.1). Si un `ENVIO` entra en medio, el commit se rechaza, el SDK relee 9 y escribe 8. Nunca escribe `2 - 1` |
| **H2** Set en vez de suma | **DESCARTADA** (`InventarioRepository.java:160-168`, `:324`) | **CONFIRMADA** hasta `6b84bdd`: `609f09c:inventario/InventarioRepository.java:63` | F1. Ocurre en "Agregar producto", no en "Agregar stock" |
| **H3** ENVIO mal calculado | **CONFIRMADA** en dos casos: reenvío manual (`InventarioRepository.java:367`) y carrito equivocado (`EnviarACarritoDialogFragment.java:164`). La aritmética es correcta | **CONFIRMADA** hasta `5829f44`: `b7539b2:inventario/InventarioRepository.java`, `transferirStockACarrito` | F3, F7, F8 |
| **H4** Venta duplicada | **DESCARTADA** por doble toque y reintento (`VenderFragment.java:433`, `VentasRepository.java:69-74`). Queda el reingreso manual (F12) | **CONFIRMADA** hasta `7f42391`: `b7539b2:vendedor/VentasRepository.java:43`, `:159` | F2 |
| **H5** Venta offline encolada | **DESCARTADA** | **DESCARTADA** | La transacción requiere red y no pasa por la cola local. Sin conexión falla y no queda nada pendiente |
| **H6** Fusión pierde stock | **DESCARTADA** | No aplica (existe desde `1534481`) | Todo en una tx con valores actuales; aborta si algo cambió (`FusionRepository.java:145-147`, `:159-161`). `fusion_id` protege reintentos. Salvedad: F5 |
| **H7** Anulación no devuelve | **CONFIRMADA** en casos poco frecuentes: `VentasRepository.java:312-341` y `:254-261` | **CONFIRMADA** entre `6b84bdd` y `7f42391`: `b7539b2:vendedor/VentasRepository.java:234` | F4, F5, F13 |
| **H8** ID normalizado | **DESCARTADA** | **DESCARTADA** | Ninguna normalización de IDs de producto en flujos de stock (2.3 e). Problema relacionado, solo visual: F10 |

---

## 4. Hallazgos

Todos se releyeron en el código antes de incluirlos. **Ninguno se ejecutó en un dispositivo.**

**Severidad** mide el daño posible sobre el stock o sobre la investigación. **Confianza** mide la certeza de que el camino existe y se comporta así.

**Antes de reproducir:**
- Hay un solo proyecto de Firebase: **todas las pruebas escriben en la base real.** Usa solo productos y carritos de prueba, nunca códigos reales.
- A = teléfono ADMIN. V = teléfono VENDEDOR.
- F1 a F4 requieren compilar la revisión indicada. No verifiqué que esas revisiones compilen con las versiones actuales de Gradle y AGP.
- Tras F1 a F4, reinstala la versión actual: todas las compilaciones dicen 1.0 y no se distinguen.

| # | Hallazgo | Severidad | Confianza | Vigente |
|---|---|---|---|---|
| F1 | "Agregar producto" sobrescribe el maestro | Alta | Alta | No (hasta `6b84bdd`) |
| F2 | Venta aplicada dos veces | Alta | Alta (Patrón A), Media (Patrón B) | No (hasta `7f42391`) |
| F3 | Envío aplicado dos veces por el SDK | Alta | Alta | No (hasta `5829f44`) |
| F4 | Anulación pierde unidades | Alta | Alta | No (`6b84bdd` a `7f42391`) |
| F11 | Sin bitácora del maestro ni versión de app | Alta | Alta | **Sí** |
| F5 | Anulación hacia producto fusionado | Media | Alta | **Sí** |
| F6 | Retirar es todo o nada | Media | Alta | **Sí** |
| F7 | Carrito equivocado al enviar | Media | Alta | **Sí** |
| F8 | Envío doble por reintento manual | Media | Media | **Sí** |
| F9 | Stock en caché sin aviso | Media | Alta | **Sí** |
| F10 | Duplicados sin código visible | Media | Alta | **Sí** |
| F12 | Venta reingresada tras cambiar de pestaña | Baja | Media | **Sí** |
| F13 | Anulación con items vacíos | Baja | Baja | **Sí** |
| F14 | Agregar stock sin confirmación offline | Baja | Alta | **Sí** |

### F1. "Agregar producto" sobrescribe el maestro (Alta / Alta)

**Dónde:** `609f09c:inventario/InventarioRepository.java:62-63`, llamado desde `609f09c:admin/AgregarProductoActivity.java:120-121`.

**Explicación:** `crearProducto` hacía `.set(producto)` sin comprobar si el código existía y sin `merge`. El documento completo se reemplazaba: stock, nombre, precio y descuento. Con el campo vacío quedaba en 0. El `.set()` también se encola offline. No deja rastro, porque el maestro no tiene bitácora. **No afecta a los carritos.**

**Reproducción (compilar `609f09c`, instalar en A; V no interviene):**
1. A: Inventario → + → código `PRZ-F1`, nombre "Prueba F1", precio 10, stock inicial 9 → Guardar.
2. A: confirmar que muestra 9.
3. A: + otra vez → mismo código `PRZ-F1`, stock inicial 1 → Guardar.
4. Revisar `inventario_maestro/PRZ-F1` en la consola.

| | Bodega |
|---|---|
| Esperado | 9 o 10 |
| Queda | **1** |

**Control en la versión actual:** el paso 3 falla con "Ya existe un producto con el código PRZ-F1".

### F2. Venta aplicada dos veces (Alta / Alta en Patrón A, Media en Patrón B)

**Dónde:** `b7539b2:vendedor/VentasRepository.java:43` (id creado fuera y sin comprobar), `:159` (items con id aleatorio en cada intento), `:132`, y `b7539b2:vendedor/VenderFragment.java:352` (Cobrar se reactiva con el ticket intacto).

**Explicación:** si el commit llegaba al servidor y se perdía la respuesta:
- **Patrón A:** el vendedor recibía error, volvía a cobrar y se creaba otra venta. Son dos tickets visibles.
- **Patrón B:** el SDK reintentaba, releía el stock ya descontado y restaba otra vez. Se ve **un solo ticket**, con items repetidos. Solo ocurre si las reglas permiten al vendedor sobrescribir una venta; si no, termina en Patrón A.

**Reproducción (compilar `b7539b2`, instalar en V; el resultado depende del momento exacto, repetir varias veces):**
1. A: crear `PRZ-F2` con 20 en bodega y enviar 9 al carrito de V.
2. V: armar un ticket de 4 unidades y tocar Cobrar.
3. V: activar el modo avión justo después.
4. **Patrón B:** desactivarlo en 2 o 3 segundos. **Patrón A:** esperar el error, desactivarlo y tocar Cobrar otra vez.
5. A: revisar `carritos/{c}/stock/PRZ-F2`, `ventas` e `items`.

| | Carrito |
|---|---|
| Esperado | 5 |
| Queda, si el primer commit llegó | **1** |

Si queda 5 con una sola venta, el primer commit no llegó: reponer stock y repetir.

**Control en la versión actual:** una sola venta y 5 unidades.

### F3. Envío aplicado dos veces por el SDK (Alta / Alta)

**Dónde:** `b7539b2:inventario/InventarioRepository.java`, `transferirStockACarrito`. No existe `refMovimiento` hasta `5829f44`.

**Explicación:** igual que el Patrón B, pero en el envío. Las unidades se conservan: el maestro baja de más y el carrito sube de más. Solo se repite si la cantidad es como máximo la mitad de la bodega; si no, el reintento dice "Stock insuficiente" aunque el envío ya se aplicó.

**Reproducción (compilar `b7539b2`, instalar en A; depende del momento exacto):**
1. A: crear `PRZ-F3` con 9 en bodega.
2. A: Enviar a carrito → 4 unidades → Enviar.
3. A: activar el modo avión justo después y desactivarlo en 2 o 3 segundos.
4. V: mirar Mi carrito. A: mirar la bodega.

| | Bodega | Carrito |
|---|---|---|
| Esperado | 5 | 4 |
| Queda, si el SDK reintentó | **1** | **8** |

### F4. Anulación pierde unidades (Alta / Alta)

**Dónde:** `b7539b2:vendedor/VentasRepository.java:234`.

**Explicación:** si el producto ya no estaba en el carrito, la anulación lo saltaba y aun así marcaba la venta como anulada. La venta sale de los reportes, así que **el faltante queda sin venta que lo explique**. Además, con líneas repetidas del mismo producto solo devolvía una.

**Reproducción (compilar `b7539b2`, instalar en A y V; es determinista):**
1. A: crear `PRZ-F4` con 9 en bodega y enviar 5 al carrito de V. Bodega 4, carrito 5.
2. V: vender 2. Carrito 3.
3. A: Detalle carrito → mantener presionado el producto → Retirar. Bodega 7, sin doc en el carrito.
4. V: Mis ventas → abrir el ticket → Anular.
5. A: revisar la bodega.

| | Bodega | Unidades totales |
|---|---|---|
| Esperado | 9 | 9 |
| Queda | **7** | **7** |

**Control en la versión actual:** V recibe "Este producto ya fue retirado"; si anula A, la bodega queda en 9.

### F5. Anulación hacia un producto fusionado (Media / Alta)

**Dónde:** `vendedor/VentasRepository.java:312-341`.

**Explicación:** la anulación usa el `sku` de la venta y no sigue `fusionado_en`. Las unidades entran en la bodega del duplicado inactivo. No aparecen en el inventario activo, y la fila de Inactivos no muestra bodega (`admin/InventarioAdapter.java`, `mostrarInactivo`). Quedan registradas como `ANULACION` con `al_almacen:true`.

**Reproducción (determinista):**
1. A: crear `PRZ-5A`, "Prueba Zeta Cinco", precio 10, stock 0.
2. A: crear `PRZ-5B`, "prueba zeta cinco", precio 10, stock 5 → "Es un producto distinto" → Crear.
3. A: Revisar duplicados → Descartados → Volver a revisar.
4. A: enviar 5 de `PRZ-5B` al carrito de V.
5. V: vender 2 de `PRZ-5B`. Carrito 3.
6. A: Revisar duplicados → se queda `PRZ-5A` → Fusionar `PRZ-5B`. Carrito `PRZ-5A` = 3.
7. V: intentar anular. Debe rechazarlo.
8. A: Corte diario → abrir el ticket → Anular.

| | Carrito `PRZ-5A` | Bodega `PRZ-5A` | Bodega `PRZ-5B` (inactivo) |
|---|---|---|---|
| Esperado | 5, o 3 con bodega 2 | 0 o 2 | 0 |
| Queda | 3 | 0 | **2** |

### F6. Retirar es todo o nada (Media / Alta)

**Dónde:** `inventario/InventarioRepository.java:485-499`; no hay campo de cantidad en `admin/StockCarritoAdapter.java`.

**Explicación:** no es un error de cálculo, pero produce 9 → 1 sin ventas. Para sacar 8 de 9 hay que retirar todo y reenviar 1. Antes de `5829f44` no dejaba ningún rastro; hoy deja `RETIRO` y `ENVIO`.

**Reproducción (determinista):**
1. A: crear `PRZ-F6` y enviar 9 al carrito. Bodega 0.
2. V: Mi carrito muestra 9.
3. A: Detalle carrito → Retirar.
4. A: enviar 1 al mismo carrito.
5. V: Mi carrito.

| | Carrito | Bodega |
|---|---|---|
| Lo que espera V | 9 | No lo ve |
| Queda | **1** | 8 |

### F7. Carrito equivocado al enviar (Media / Alta)

**Dónde:** `admin/EnviarACarritoDialogFragment.java:140`, `:164`, y lectura de la posición en `:75`. Existe desde `ae117b6`.

**Explicación:** el selector se carga dos veces. La segunda, al llegar los "(tiene N)", `AbsSpinner.setAdapter` vuelve a la posición 0 (comprobado en AOSP android-35). Si el admin ya eligió otro carrito, se envía al primero. El Toast nombra el carrito real y queda el `ENVIO`. Con buena señal la ventana es breve.

**Reproducción (usar señal débil y 2 carritos de prueba):**
1. A: Inventario → menú de `PRZ-F7` (10 en bodega) → Enviar a carrito.
2. A: elegir enseguida el segundo carrito, antes de que aparezcan los "(tiene N)".
3. A: esperar a que aparezcan: el selector vuelve al primero.
4. A: escribir 3 → Enviar, sin corregir el carrito.
5. V (del segundo carrito): Mi carrito.

| | Carrito 1 | Carrito 2 |
|---|---|---|
| Esperado | Sin cambio | +3 |
| Queda | **+3** | Sin cambio |

### F8. Envío doble por reintento manual (Media / Media)

**Dónde:** `inventario/InventarioRepository.java:367` (cada llamada genera otro marcador); `admin/EnviarACarritoDialogFragment.java:118-121` (reactiva el botón con el diálogo abierto).

**Explicación:** el marcador protege del reintento del SDK, no del usuario. Si el commit llegó y el SDK agota los reintentos sin señal, el admin ve un error y puede enviar de nuevo. Quedan dos `ENVIO`.

**Reproducción (depende del momento exacto; repetir):**
1. A: abrir Enviar a carrito con `PRZ-F8` (9 en bodega), 4 unidades → Enviar.
2. A: activar el modo avión justo después y **mantenerlo** hasta que salga el error.
3. A: desactivarlo, confirmar en la consola que el envío se aplicó, y tocar Enviar otra vez.

| | Bodega | Carrito |
|---|---|---|
| Esperado | 5 | 4 |
| Queda, si el primer commit llegó | **1** | **8** |

### F9. Stock en caché sin aviso (Media / Alta)

**Dónde:** `vendedor/VenderFragment.java:97`, `vendedor/MiCarritoFragment.java:83`, `admin/DetalleCarritoFragment.java:69`, `inventario/InventarioRepository.java:47`. Ninguno usa `isFromCache` ni `MetadataChanges`.

**Explicación:** un teléfono sin señal sigue mostrando el último valor, sin avisar. Al reconectar salta al valor real. **No es una pérdida de stock:** es un salto en pantalla que parece una caída de golpe.

**Reproducción (determinista):**
1. A: dejar `PRZ-F9` con 9 en el carrito de V.
2. V: abrir Mi carrito (muestra 9) y activar el modo avión.
3. A: Retirar y enviar 1 (como en F6).
4. V: sigue mostrando 9. Puede cerrar y abrir la pantalla.
5. V: desactivar el modo avión.

| | Pantalla de V | Stock real |
|---|---|---|
| Durante los pasos 3 y 4 | 9 | **1** |
| Después del paso 5 | **1**, de golpe | 1 |

### F10. Duplicados sin código visible (Media / Alta)

**Dónde:** `admin/InventarioAdapter.java:76-77`, `admin/StockCarritoAdapter.java:52`, `vendedor/StockDisponibleAdapter.java`, `admin/TransferirStockDialogFragment.java:62`.

**Explicación:** ninguna lista activa muestra el código. Con dos productos del mismo nombre, se puede mirar, enviar o vender el equivocado. El stock no cambia, pero parece que bajó. "01" y "1" siguen siendo productos distintos.

**Reproducción (determinista):**
1. A: crear `PRZ-10A`, "Prueba Finder", 9 en bodega.
2. A: crear `PRZ-10B`, "Prueba Finder", 1 en bodega → "Es un producto distinto" → Crear.
3. A: enviar los 9 y la 1 al carrito de V.
4. V: abrir Vender y Mi carrito.

| | Lo que ve V |
|---|---|
| Esperado | Dos filas distinguibles |
| Queda | Dos filas "Prueba Finder" idénticas, con 9 y 1, sin código |

### F11. Sin bitácora del maestro ni versión de app (Alta / Alta)

**Dónde:** M1, M2, M3, M7 y M8; `inventario/MovimientosRepository.java:50`; `app/build.gradle:14-15`.

**Explicación:** no causa pérdidas, pero impide investigarlas. Un cambio en el maestro no deja rastro, y ningún documento dice qué versión lo hizo. Por esto el caso Finder no se puede cerrar solo con el código.

**Verificación (determinista):**
1. A: anotar la bodega de `PRZ-F11` y agregar 5.
2. Consola: la bodega cambió y no existe ningún documento que registre quién, cuándo ni cuánto.

### F12. Venta reingresada tras cambiar de pestaña (Baja / Media)

**Dónde:** `vendedor/VendedorHomeActivity.java:38`, `:125`; `vendedor/VenderFragment.java:297`.

**Explicación:** cambiar de pestaña crea otro fragmento con el ticket vacío. Si el cobro anterior termina después, no se muestra nada. El vendedor puede creer que falló y cobrar de nuevo. Son dos ventas con movimientos, visibles.

**Reproducción (usar señal lenta):**
1. V: `PRZ-F12` con 9 en el carrito. Armar un ticket de 4 → Cobrar.
2. V: cambiar enseguida a Mi carrito y volver a Vender. Ticket vacío, sin mensaje.
3. V: armar otra vez el ticket de 4 → Cobrar.

| | Carrito | Ventas |
|---|---|---|
| Esperado por el vendedor | 5 | 1 |
| Queda, si el primer cobro llegó | **1** | **2** |

### F13. Anulación con items vacíos (Baja / Baja)

**Dónde:** `vendedor/VentasRepository.java:254-261`.

**Explicación:** los items se leen con `get()`, que recurre a la caché, y no se comprueba si la lista está vacía. Con lista vacía la venta se anularía sin devolver nada. Requiere una caída de red entre dos llamadas y que los items no estén en caché, y la factura abierta normalmente ya los dejó ahí (`DetalleFacturaDialogFragment.java:171`). **Posible solo en teoría:** no tengo un escenario manual fiable.

### F14. Agregar stock sin confirmación offline (Baja / Alta)

**Dónde:** `admin/DialogoStockBodega.java:52-66`; `inventario/InventarioRepository.java:324`.

**Explicación:** el diálogo se cierra sin esperar el resultado, y sin señal la suma queda encolada. **Solo sube stock:** no explica el reporte, pero puede descuadrar el inventario.

**Reproducción (determinista):**
1. A: `PRZ-F14` con 5 en bodega. Activar el modo avión.
2. A: agregar 5. Repetir pensando que no se aplicó.
3. A: desactivar el modo avión.

| | Bodega |
|---|---|
| Esperado por el admin | 10 |
| Queda | **15** |

---

## 5. Cobertura de la bitácora

| Escritura | ¿Genera movimiento? | ¿Misma tx? | ¿Antes y después? | ¿Versión de app? |
|---|---|---|---|---|
| C1 Venta | Sí | Sí | Sí, del carrito | No |
| C2 Anulación al carrito | Sí | Sí | Sí, del carrito | No |
| C3 Envío, carrito | Sí | Sí | Sí, del carrito | No |
| C4 Retiro, carrito | Sí | Sí | Sí, del carrito | No |
| C5 Baja de doc en 0 | Sí, `RETIRO` de 0 | Sí | Sí, 0 → 0 | No |
| C6, C7 Fusión, se queda | Sí | Sí | Sí, del carrito | No |
| C8 Fusión, duplicado | En el producto que se queda | Sí | No del duplicado | No |
| **M1 Crear producto** | **No** | — | **No** | No |
| **M2 Reactivar y agregar** | **No** | — | **No** | No |
| **M3 Agregar stock** | **No** | — | **No** | No |
| **M4 Envío, maestro** | Indirecto, `ENVIO` | Sí | **No del maestro** | No |
| **M5 Retiro, maestro** | Indirecto, `RETIRO` | Sí | **No del maestro** | No |
| M6 Anulación a bodega | Sí, `al_almacen:true` | Sí | Sí, del maestro | No |
| **M7 Fusión, se queda** | **No** | — | **No** | No |
| **M8 Fusión, duplicado** | **No** | — | **No** | No |

**Las 8 escrituras de `stock_almacen` no tienen bitácora propia en el maestro.** M6 es la única que guarda antes y después del maestro, y lo hace en la bitácora de un carrito.

**Puntos exactos donde faltaría registrar movimientos:**

1. `inventario/InventarioRepository.java:169`: stock inicial al crear.
2. `inventario/InventarioRepository.java:125`: reactivar y agregar stock.
3. `inventario/InventarioRepository.java:324`: agregar stock.
4. `inventario/InventarioRepository.java:414`: antes y después del maestro al enviar.
5. `inventario/InventarioRepository.java:496`: antes y después del maestro al retirar.
6. `inventario/FusionRepository.java:164`: bodega del producto que se queda.
7. `inventario/FusionRepository.java:171`: bodega del duplicado.
8. `inventario/MovimientosRepository.java:50`: versión de app, ausente en todos los movimientos.

Al auditar la bitácora:
- Excluye los movimientos `al_almacen:true` de la cadena del carrito: sus valores son del maestro.
- El historial de la app muestra como máximo 200 movimientos (`MovimientosRepository.java:22`). Usa la consola.
- Solo hay movimientos desde que cada teléfono instaló `5829f44` o posterior.

---

## 6. Reglas y accesos externos

### Reglas

**`firestore.rules` no está en el repo ni en el historial**, y `firebase.json` solo declara índices. Lo siguiente sale de `docs/`, **no de las reglas publicadas**.

| Punto a confirmar | Resultado | Fuente |
|---|---|---|
| El VENDEDOR actualiza `cantidad_disponible` sin venta ni movimiento (solo valida `>= 0`) | **Sí, según los documentos. Lo de `>= 0` no tiene respaldo:** el documento dice que puede cambiar *cualquier campo*, y `>= 0` solo aparece en la fase 4 propuesta | `docs/reglas-blindaje-ventas.md:185`, `:227-232` |
| El ADMIN escribe stock del maestro y carritos sin restricción ni bitácora | **Sí, según los documentos** | `docs/reglas-fusion-duplicados.md:60`, `:160` |
| Un VENDEDOR puede crear `ENVIO`, `RETIRO` o `FUSION` | **Sí en su carrito, si se publicó el bloque propuesto:** `tipo` no depende del rol y `antes`/`despues` no se validan. La app nunca lo hace | `docs/reglas-blindaje-ventas.md:114-122` |

**¿Alguna operación escribe stock y venta por separado?** **No, en ninguna versión.** Venta, items, stock y movimiento van en un solo commit: si una regla rechaza un documento, se rechaza todo. Lo que ocurre fuera de la transacción no toca cantidades (costo en carritos, despublicar tras fusionar).

**Consecuencia:** ninguna regla documentada exige un movimiento junto con el stock. Una app antigua seguiría restando stock sin dejar movimiento.

### Accesos que saltan las reglas

**En el repo y su historial no hay** Admin SDK, cuentas de servicio, Cloud Functions ni scripts. Las coincidencias de `initializeApp` son del SDK cliente (`WPApplication`, `GestionUsuariosRepository`). `app/build.gradle` solo incluye `firebase-firestore` y `firebase-auth`.

**Fuera del repo, sin poder auditarlo:**
- **Otra app registrada:** `app/google-services.json` tiene dos clientes, `com.nexbytes.wpfacturaciondemo` y `com.nexbytes.wpfacturacion`. Este repo solo compila el primero. Si existe un APK del segundo, escribe en la misma base.
- **Consola de Firebase:** salta las reglas y no deja rastro en la app.
- **Pruebas sobre la base real:** un solo proyecto, sin flavors ni emulador. Las listas de `docs/pruebas-telefono-*.md` escriben en producción.
- **Cloudflare Worker:** según `CLAUDE.md` solo maneja fotos. Falta confirmar que no tenga credenciales de Firestore.

### Versión de la app

- Se define en `app/build.gradle:14-15`: `versionCode 1`, `versionName "1.0"`. **No ha cambiado desde `659d48a`.**
- **La app no registra su versión en ningún documento.** `BuildConfig` solo se usa para `DEBUG` (`util/Config.java:6`).
- No hay tags ni APK en el repo (`/app/release/` está en `.gitignore`).

---

## 7. Consultas manuales para el caso de la raqueta

Son de solo lectura. No edites documentos. Si la consola pide un índice, no lo crees desde el enlace: quita un filtro u ordena a mano.

### Paso 1: localizar todos los documentos del producto

| Colección | Filtro | Campos |
|---|---|---|
| `inventario_maestro` | `nombre >= "Raqueta"` y `nombre < "Raquetb"`. Distingue mayúsculas: repetir con `raqueta` y `RAQUETA` | ID, `nombre`, `stock_almacen`, `activo`, `precio_base`, `precio_compra`, `descuento_max`, `fusionado_en`, `fusion_id`, `eliminado_el`, `reactivado_el`, `no_duplicado_de` |
| `inventario_maestro` | `fusionado_en == {sku}`, por cada código hallado | Los duplicados fusionados en él |
| `carritos` | Sin filtro | ID, `nombre`, `estado`, `vendedores_asignados` |
| `carritos/{c}/stock/{sku}` | Abrir por cada carrito y cada código | `cantidad_disponible`, `nombre_producto`, `precio_base_congelado` |
| `usuarios` | Sin filtro | `rol`, `carrito_activo_id` |

Si hay más de una "Finder", revisa primero F10.

### Paso 2: saber qué versión corrió

Toma ventas del carrito desde antes del incidente hasta hoy:

| Colección | Filtro | Qué mirar |
|---|---|---|
| `ventas` | `carrito_id == {c}`, `fecha == {yyyy-MM-dd}` | ID, `vendedor_nombre`, `timestamp`, `resumen_productos`, `total_ticket`, `anulada`, `costo_total` |
| `ventas/{id}/items` | Abrir la subcolección | IDs de los documentos |
| `carritos/{c}/movimientos/{ventaId}_venta_000` | Abrir por ID | Si existe |

| Lo que encuentras | Build del teléfono |
|---|---|
| `costo_total` ausente en la venta | Anterior a `6b84bdd` |
| Items con ID aleatorio | Anterior a `7f42391` |
| Items `000`, `001`, sin movimiento | Entre `7f42391` y `5829f44` |
| Items `000`, con movimiento | `5829f44` o posterior |
| **Venta sin movimiento, posterior al primer movimiento de ese vendedor** | **Ese teléfono sigue o volvió a una app vieja** |

En cada teléfono por USB: `adb shell dumpsys package com.nexbytes.wpfacturaciondemo | grep -E 'firstInstallTime|lastUpdateTime'`

### Paso 3: revisar la cadena de movimientos

| Colección | Filtro | Campos |
|---|---|---|
| `carritos/{c}/movimientos` | `producto_id == {sku}`, ordenado por `timestamp` descendente | `timestamp`, `tipo`, `cantidad`, `antes`, `despues`, `uid`, `nombre`, `ref`, `al_almacen` |
| `carritos/{c}/movimientos` | `producto_origen == {sku}` | Fusiones de ese código |

Lee del más antiguo al más reciente, sin los `al_almacen:true`. Cada `antes` debe ser igual al `despues` anterior. **Un salto en la cadena es una escritura sin bitácora.**

### Paso 4: revisar ventas y anulaciones

| Colección | Filtro | Qué mirar |
|---|---|---|
| Grupo de colecciones `items` | `producto_id == {sku}` | `ticket_id`, `carrito_id`, `vendedor_nombre`, `fecha`, `cantidad` y el ID del documento. Si un `ticket_id` se repite, es Patrón B (F2) |
| `ventas` | `carrito_id == {c}`, `fecha == {d}` | Dos tickets con igual `resumen_productos` y `total_ticket`, separados por segundos: Patrón A |
| `ventas` | `anulada == true`, `carrito_id == {c}`, `fecha == {d}` | Por cada una, que exista `carritos/{c}/movimientos/{ventaId}_anulacion_000`. Si falta: F4, F13 o app antigua |

Filtra por `carrito_id`, no por vendedor: un carrito admite varios vendedores y el admin también puede vender. Ver también `docs/verificacion-descuadre-stock.md`, secciones 3 y 4.

### Paso 5: revisar la consola de Firebase

- **Reglas:** copiar las publicadas y anotar las fechas de su historial.
- **Configuración del proyecto:** ver si `com.nexbytes.wpfacturacion` tiene instalaciones o actividad.
- **Registros y recuperación:** los registros de acceso a datos y PITR no vienen activados por defecto, y PITR solo cubre días recientes. Si estaban activos, pueden mostrar el valor anterior del maestro.

### Paso 6: interpretar una caída de 8

| Maestro | Carrito | Rastro | Causa |
|---|---|---|---|
| −8, queda 1 exacto | Sin cambio | Ninguno | F1, consola u otra app |
| −8 | +8 | Un `ENVIO` de 8 | Envío normal; verificar destino (F7) |
| −8 | +8 | Dos `ENVIO` de 4 | F8 |
| −8 | +8 | Sin movimientos | F3, o envío normal anterior a la bitácora |
| +8 | −8 | `RETIRO` y `ENVIO` | F6 |
| Sin cambio | −8 | `VENTA` | Ventas reales, quizá de otro vendedor |
| Sin cambio | −8 | Sin movimiento; `ticket_id` repetido | F2, Patrón B |
| Sin cambio | −8 | Venta anulada sin `ANULACION` | F4 o F13 |
| Sin cambio | −8 | Sin movimiento y sin venta | App vieja, consola u otra app |
| Sin cambio | Sin cambio real | Cadena correcta | Visual: F9, F10, o el vendedor cambió de carrito |

**Del cliente hace falta:** fecha y hora aproximadas, quién lo vio, en qué pantalla, y si vio el 9 y el 1 en la misma.

---

## 8. Puntos no concluyentes

| Punto | Por qué | Qué falta |
|---|---|---|
| **Causa del caso Finder** | No hay ningún dato de producción en esta auditoría | Sección 7 |
| **Dónde bajó el stock** | Los caminos de maestro y carrito son distintos | Pasos 1 y 3 |
| **Versión de cada teléfono en cada fecha** | `versionCode` fijo y sin registro; el repo no guarda APK ni tags | Paso 2 y `adb` |
| **Reglas publicadas** | No están en el repo; no se sabe qué fases se aplicaron | Copiarlas de la consola |
| **Patrón B** | Requiere que el vendedor pudiera sobrescribir una venta | Reglas de `ventas` vigentes en esas fechas |
| **`com.nexbytes.wpfacturacion`** | Está registrada en Firebase, pero su código no está en este repo | Confirmar si existe un APK |
| **Ediciones manuales en la consola** | No dejan rastro en la app | Preguntar quién tiene acceso; registros si estaban activos |
| **Pruebas sobre productos reales** | Las guías piden productos de prueba, pero nada lo impone | `uid` y fechas en movimientos y ventas |
| **Cloudflare Worker** | Su código no está aquí | Confirmar que no tenga credenciales de Firestore |
| **Fechas de instalación y merge** | `gh` no tiene sesión, el clon es del 6-nov (reflog vacío), y fecha de commit no es fecha de instalación | `gh auth login`, `adb` y notas de entrega |
| **Índices desplegados** | `docs/reglas-mis-articulos.md:5` dice que no se desplegó nada; no sé si eso cambió | Consola → Índices |
| **Dos errores de borde en la venta** | `esErrorDeRed` (`VentasRepository.java:371`) cubre solo dos códigos y `VentaSinConfirmar` guarda un solo id. Solo posible en teoría; confianza Baja | Sin escenario manual fiable |
| **Reproducciones** | Ningún escenario se ejecutó. Los resultados salen de leer el código, el SDK 25.1.1 y AOSP android-35 | Ejecutarlas con datos de prueba |

**Sin datos, esto es orientación y no un veredicto:** "varios productos, de golpe, no todos los días" encaja mejor con acciones puntuales del admin (F1, F6) que con fallos de red (F2, F3). Empieza por los pasos 1 y 2 de la sección 7.
