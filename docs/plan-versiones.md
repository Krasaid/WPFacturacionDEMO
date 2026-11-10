# Plan de versiones

Ramas de la v2 en el orden que fijó el dueño, y lo que queda para la v3 y la v4. Cada rama se entrega sin merge; el dueño la aprueba y
entonces se hace `git merge --no-ff` a `main`, push y se borra la rama. Este archivo se actualiza al
cerrar cada una.

## Ramas

| # | Rama | Qué resuelve | Estado |
|---|---|---|---|
| 1 | `chore/versionado` | Versión 2.0.0 y bloqueo por versión mínima (`docs/release.md`) | En `main` (`b9e2ab1`) |
| 2 | `feat/bitacora-completa` | Bitácora del inventario maestro y `app_version` en movimientos | En `main` (`6eb7183`) |
| 3 | `fix/sesion-restaurada` (T6) | Recuperar la sesión cuando Android restaura una Home | En `main` (`07bcff6`) |
| 4 | `chore/debug-emulador` (T1) | App de debug contra los emuladores de Firebase, franjas "MODO PRUEBA" / "PRODUCCIÓN", seed (`docs/pruebas-emulador.md`) | En `main` (`3406524`) |
| 5 | `fix/envio-doble` (F8) | Un envío de stock repetido no suma dos veces: mismo id en cada reintento, comprobación al reabrir | En `main` (`53f96aa`) |
| 6 | `fix/selector-carrito` (F7) | El selector conserva el carrito elegido por id; confirmación "¿Enviar N de X a carrito?" | En `main` (`953ceca`) |
| 7 | `fix/venta-sin-confirmar` | Todo error de la venta que no sea claramente permanente cuenta como "sin confirmar" y reutiliza el mismo `ventaId` | En `main` (`7c13743`) |
| 8 | `fix/codigo-visible` (F10) | Código del producto, discreto, en todas las listas y selectores de productos | En `main` (`8d48982`; Top ganancia en `946177f`) |
| 9 | `chore/crashlytics` (T4) | Reporte de fallos solo en release (`docs/crashlytics.md`) | En `main` (`1d6149f`) |

### Detalle de lo pendiente

**`fix/venta-sin-confirmar`.** Solo son permanentes: permiso denegado, datos inválidos y stock
insuficiente. Cualquier otro error de `crearTicket` deja la venta "sin confirmar" y el reintento usa
el mismo `ventaId`, para que una respuesta perdida nunca cree una segunda venta. Se prueba con el
emulador apagado a mitad de la venta.

**`fix/codigo-visible` (F10).** Mostrar el código del producto de forma discreta en
`InventarioAdapter`, `StockCarritoAdapter`, `StockDisponibleAdapter`,
`TransferirStockDialogFragment` y demás listas o selectores de productos.

**`chore/crashlytics` (T4).** Dependencia y plugin aprobados. Recolección solo en release. Claves
`app_version`, `rol` y `carrito`. Usuario = uid, nunca el PIN ni el identificador de login. Decir qué
hay que activar en la consola.

### Decisiones tomadas

- F8 queda como está: tras un error dudoso ofrece "Reintentar" con el mismo id y consulta al
  servidor al reabrir el diálogo. El aviso dice "El envío anterior de N de X sí se aplicó."
- F7 no se prueba a mano: la ventana de la carrera no se abre en el AVD. La cubre
  `SelectorCarritoTest`, que falla sin el arreglo.
- Venta sin confirmar: solo liberan la venta permiso denegado, datos inválidos, stock insuficiente y
  producto inexistente o unificado. Venta y envío usan la misma regla.
- `fix/mensaje-venta-confirmada` no hace falta: tras el reintento se ve primero "Venta registrada" con
  el ticket vacío (comprobado en el AVD). El texto del error de la factura cambia en la v3.

## Al terminar las ramas

Ramas de la v2 cerradas. Release compilado desde `1d6149f` el 10-nov-2026: firma `ca13f63e…308d`
(`C=SV`), `versionCode` 2, sin instalar en ningún teléfono.

1. Compilar el release desde `main` (`docs/release.md`).
2. Verificar con `apksigner` la huella SHA-256 de `docs/release.md` y `versionCode` 2.
3. Dar la lista exacta de lo que hay que publicar en la consola **antes de instalar**:
   reglas nuevas (`docs/reglas-bitacora-maestro.md` y las demás `docs/reglas-*.md` que falten),
   documento `configuracion/app` con `version_minima`, y lo que pida Crashlytics.
4. Escribir las notas para el cliente en `docs/notas-v2.md`, sin términos técnicos.

## Antes de instalar (consola)

Se instala la **2.1.2** (`versionCode` 5): incluye todo lo de la v2, el panel de bitácora, su acceso
visible y el cuadre de inventario. La 2.0.0 y la 2.1.0 no llegan a ningún teléfono (a la 2.1.0 le falta el acceso a la bitácora
desde la Home).

- Reglas: publicar el bloque 8 (bitácora del inventario maestro, versión final en
  `docs/reglas-bitacora-maestro.md`) y el bloque 9 (panel de bitácora, `docs/reglas-panel-bitacora.md`).
  Después, comparar con `diff` la consola y `firestore.rules`.
- Índices del panel, **a mano en la consola** (`docs/reglas-panel-bitacora.md`): tres compuestos de
  grupo de colecciones en `movimientos` (`uid`, `tipo` y `producto_id`, cada uno con `timestamp`
  descendente) y la exención de `timestamp` descendente en grupo de colecciones. Si se usa la CLI,
  antes `firebase firestore:indexes` y comparar con `firestore.indexes.json`, sin borrar nada.
- Crear `configuracion/app` con `version_minima` (número) = 5: solo funciona la 2.1.2 o una posterior.
- Activar Crashlytics (`docs/crashlytics.md`) y hacer el fallo de prueba con
  `~/releases/wpfacturacion-2.1.2.apk` en un teléfono que no sea de vendedor.
- Release: `~/releases/wpfacturacion-2.1.2.apk`, compilado el 10-nov-2026 desde `main` en `e43b999`,
  con la huella `ca13f63e…308d` y `versionCode` 5 comprobados con `apksigner`. SHA-256 del archivo:
  `58319dd41a594304d0a5ee6197598a2f093e6c8b62dc37f4b9c0c4a8fbe1ea56`. Respaldarlo junto con la keystore.
  El cuadre no necesita reglas ni índices nuevos: usa los de `ventas` (`carrito_id` + `timestamp`) e
  `items` (`carrito_id` + `fecha`) que ya están en `firestore.indexes.json`.
  Las anteriores están en `~/releases/obsoletas/` y no se instalan: 2.0.0 (SHA-256 `1a085476…37c4`),
  2.1.0 (`c15182c`, SHA-256 `2d456d11…12c3`) y 2.1.1 (`60afd56`, SHA-256 `5562be31…815f`).

## Día de la reinstalación

Todos los teléfonos juntos, con internet y fuera del horario de venta.

1. Evidencia con adb de cada teléfono antes de desinstalar (`dumpsys package`: `firstInstallTime` y
   `lastUpdateTime`):

   ```sh
   adb shell dumpsys package com.nexbytes.wpfacturaciondemo | grep -E 'firstInstallTime|lastUpdateTime'
   ```

2. Abrir la app con internet y confirmar en la consola que las últimas ventas de cada teléfono están
   sincronizadas.
3. Publicar o descartar borradores del catálogo; confirmar que no queda ninguna venta sin confirmar.
   La versión instalada hoy no guarda ese pendiente: se confirma con el paso 2.
4. Desinstalar e instalar la 2.1.2 por cable, desde la laptop:

   ```sh
   sha256sum ~/releases/wpfacturacion-2.1.2.apk
   adb -s <serie> uninstall com.nexbytes.wpfacturaciondemo
   adb -s <serie> install ~/releases/wpfacturacion-2.1.2.apk
   ```

   Iniciar sesión y hacer una venta de prueba con un producto de prueba.
5. Conteo físico por carrito y bodega, firmado por el cliente: línea base de la bitácora. Desde ahí,
   "Verificar" en la Bitácora de stock marca cualquier cambio sin registro.

## v2.1: panel de bitácora

| Rama | Qué resuelve | Estado |
|---|---|---|
| `feat/panel-bitacora` | "Bitácora de stock" (solo ADMIN): bodega y carritos juntos, filtros en hoja inferior, detalle con factura y contraparte, "Verificar" de un producto o de todo el inventario (con confirmación) y `app_version_name` en los movimientos nuevos. Solo lectura. `versionCode` 3, `versionName` 2.1.0 | En `main` (`c15182c`) |
| `fix/acceso-bitacora` | El panel solo estaba en el menú lateral, décimo. Ahora: tarjeta en la Home del admin, entrada del menú junto a Carritos, "Ver movimientos" en el menú de cada producto y "Movimientos de este carrito" en su detalle. Solo ADMIN. `versionCode` 4, `versionName` 2.1.1 | En `main` (`60afd56`) |
| `feat/cuadre-inventario` | "Cuadre de inventario" como pestaña inicial del panel (ventas desde `ventas/items`, envíos/retiros/anulaciones de la bitácora), con aviso de ventas sin registro (versión antigua); "Movimientos" queda como segunda pestaña, agrupada por día y con frases; mensajes según la causa del fallo de carga. `versionCode` 5, `versionName` 2.1.2 | En `main` (`e43b999`) |

Notas para el cliente en `docs/notas-v2.1.md`; reglas e índices en `docs/reglas-panel-bitacora.md`.

## v3: fallas de la app, sin reglas nuevas

Los códigos F y T son de `docs/auditorias/AUDITORIA_STOCK.md` y `docs/auditorias/DEUDA_TECNICA.md`.

- **Agregar stock con doble suma por reintento manual:** `agregarStockAlmacen` y
  `reactivarYAgregarStock` generan el id en cada llamada. Mismo arreglo que F8.
- **`crearProducto` tras una respuesta perdida:** responde "Ya existe un producto con el código…"
  aunque la creación sí se aplicó.
- **Texto tras una venta reintentada:** cambiar "No se pudo cargar la factura" por "La venta se
  registró. La factura estará en Mis ventas en cuanto haya conexión". Hoy se ve primero "Venta
  registrada" con el ticket vacío, pero el error es lo último que queda en pantalla.
- **Pantallas restauradas fuera de las Home:** `CambiarPinActivity`, `EditarProductoPublicoActivity`
  y otras secundarias se restauran con la sesión vacía.
- **`fix/mensajes-error-venta`:** mensajes claros para los rechazos que hoy salen crudos.
- **`fix/uid-capturado-en-venta`:** fijar el uid al inicio de `crearTicket`, como el carrito.
- **F6:** retiro parcial de un carrito (hoy retirar es todo o nada).
- **T5:** avisar cuando un reporte alcanza su límite.
- **T7 + T8:** pruebas de los cálculos de venta, y el mismo redondeo en pantalla y al guardar.
- **T9:** mensajes de login distintos (PIN incorrecto, sin conexión, demasiados intentos).
- **T10:** errores de lectura visibles en Vender, Detalle de carrito y selectores.
- **T11:** PIN temporal aleatorio, mostrado una sola vez.
- **Pantalla chica (360×640 dp):** en Vender solo cabe una línea completa del ticket; en Mis
  artículos la lista del corte del día mide unos 42 dp. Ver `docs/capturas/v2/README.md`.
- **Plurales:** "1 tickets" (Mis artículos, Productos más vendidos) y "1 uds." (Productos más
  vendidos).

## v4: reglas nuevas

Cambian reglas que están en producción: publicarlas solo con todos los teléfonos en v2 o superior.

- **`reglas/blindaje-stock`:** movimiento obligatorio en cada cambio de `cantidad_disponible`
  (`existsAfter` + `antes`/`despues`).
- **`ENVIO`, `RETIRO` y `FUSION` solo para ADMIN** en la bitácora de carritos.
- **T13:** anulación solo el mismo día según la hora del servidor, con movimiento `ANULACION`
  obligatorio.
- **Usuario inactivo:** puede cambiar su `debe_cambiar_pin`
  (`ReglasFirestoreTest.inactivoNoPuedeCambiarSuPropioPerfil`).
- **F5:** anulación hacia un producto fusionado (seguir `fusionado_en`).
- **F9:** aviso cuando el stock en pantalla viene de la caché.

## Al tocar ese código

El resto de `docs/auditorias/DEUDA_TECNICA.md` marcado CUANDO SE TOQUE se resuelve en la rama que
toque ese código, no en una rama propia.
