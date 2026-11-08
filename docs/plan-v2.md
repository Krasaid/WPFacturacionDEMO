# Plan de la v2

Orden de las ramas de la v2 que fijó el dueño. Cada rama se entrega sin merge; el dueño la aprueba y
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
| 7 | `fix/venta-sin-confirmar` | Todo error de la venta que no sea claramente permanente cuenta como "sin confirmar" y reutiliza el mismo `ventaId` | Por aprobar |
| 8 | `fix/codigo-visible` (F10) | Código del producto, discreto, en todas las listas y selectores de productos | Pendiente |
| 9 | `chore/crashlytics` (T4) | Reporte de fallos solo en release | Pendiente |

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

## Al terminar las ramas

1. Compilar el release desde `main` (`docs/release.md`).
2. Verificar con `apksigner` la huella SHA-256 de `docs/release.md` y `versionCode` 2.
3. Dar la lista exacta de lo que hay que publicar en la consola **antes de instalar**:
   reglas nuevas (`docs/reglas-bitacora-maestro.md` y las demás `docs/reglas-*.md` que falten),
   documento `configuracion/app` con `version_minima`, y lo que pida Crashlytics.
4. Escribir las notas para el cliente en `docs/notas-v2.md`, sin términos técnicos.

## Para la v3

- Agregar stock a bodega con doble suma por reintento manual (`agregarStockAlmacen`,
  `reactivarYAgregarStock`). Anotado en `docs/pendientes.md`.
