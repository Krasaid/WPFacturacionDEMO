# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

Android app (Java, single `app` module, package `com.nexbytes.wpfacturaciondemo`) for billing/inventory of mobile vendor carts ("carritos"). Backend is Firebase (Auth + Firestore, no Cloud Functions or Storage SDK). UI text, identifiers and Firestore fields are in Spanish. minSdk 26, compileSdk 37, Java 11, Gradle Groovy DSL with a version catalog (`gradle/libs.versions.toml`).

## Commands

Run from the repo root (on Windows use `gradlew.bat` or `./gradlew` in Git Bash):

- Build debug APK: `./gradlew assembleDebug`
- Unit tests (JVM): `./gradlew testDebugUnitTest`
- Single test class: `./gradlew testDebugUnitTest --tests "com.nexbytes.wpfacturaciondemo.catalogo.CatalogoValidadorTest"`
- Instrumented tests (needs device/emulator): `./gradlew connectedDebugAndroidTest`
- Firestore indexes live in `firestore.indexes.json` (referenced by `firebase.json`); deploy with `firebase deploy --only firestore:indexes`. There are no committed Firestore security rules: new rule blocks go in `docs/reglas-blindaje-ventas.md` for the owner to paste into the console (it also records which existing rules the app relies on and the deploy order).

No lint/format tooling is configured beyond Android's defaults. `google-services.json` is required by the google-services plugin; `WPApplication` falls back to hardcoded `FirebaseOptions` if auto-init fails.

Build quirks: the Gradle daemon is pinned to JDK 25 (`gradle/gradle-daemon-jvm.properties`, auto-provisioned via foojay) while app code compiles at Java 11. The Firebase BoM version is hardcoded in `app/build.gradle` (33.7.0); the `firebaseBom` entry in `libs.versions.toml` is unused, so bump it in `app/build.gradle`.

## Architecture

**Auth and routing.** Login is username + PIN: `AuthHelper` appends the fixed domain `@wpfacturacion.com` to build an email for Firebase Auth (PIN = password), then loads the profile from `usuarios/{uid}` (`estado` must be `ACTIVO`; fields `rol`, `nombre`, `carrito_activo_id`, `debe_cambiar_pin`). The profile goes into the `SessionManager` singleton. `RouterActivity` dispatches: no session → `LoginActivity`; `debe_cambiar_pin` → `CambiarPinActivity`; role `ADMIN` → `admin/AdminHomeActivity`; otherwise `vendedor/VendedorHomeActivity`. Two role-specific UI trees therefore exist side by side.

**Packages by feature.** Each uses the same layering: Fragment/Activity → `*Repository` (direct Firestore access, callback-based, no DI) → plain model classes.
- `admin/` – admin home with fragments: inventory, carts (carritos), users, cut-off reports host, receipt config, public catalog. Users are managed via `GestionUsuariosRepository`.
- `vendedor/` – seller UI: sell (`VenderFragment`), my cart stock, invoices (`FacturaRepository`, `VentasRepository`), history.
- `corte/` – daily cut-off ("corte diario") reporting: `CorteViewModel` + `CorteDiarioPagerAdapter` (ViewPager2 tabs) and repositories aggregating `ventas`. Date handling goes through `util/FechaUtils`.
- `inventario/` – shared inventory models/repository (master inventory vs. per-cart stock), the stock movement log (`MovimientoStock`, `MovimientosRepository`) and `PreciosEnvio` (which frozen prices a cart keeps when stock is sent).
- `catalogo/` – public catalog pipeline (product prep, photo selection/processing, validators, Firestore mapper). Data sources are abstracted (`CatalogoFuenteLectura` with Firestore and simulated implementations) so logic is unit-testable; it has most of the unit tests (`app/src/test`). The other tested pure classes are `corte/AgregadorReportes`, `vendedor/ReglasVenta`, `inventario/PreciosEnvio` and `inventario/MovimientoStock`: keep Firestore and Android types out of them, because JVM tests cannot load classes like `FirebaseFirestoreException.Code` (its static initializer uses `SparseArray`). Preparation is local-first: drafts and photos are stored on disk (`getNoBackupFilesDir()/catalogo_preparaciones/v1/`, managed by `CatalogoPreparacionRepository`) and only `CatalogoPublicador.publicar` touches the network. It blocks (`Tasks.await`), so it must run on `CatalogoTrabajoLocal.IO`. It writes the whole `catalogo_publico/{id}` document with `set` (no merge); `despublicar` only sets `activo:false`. `CatalogoDocumentoMapper` rejects any document with fields outside its `CAMPOS_PUBLICOS` set, so a schema change must also update the mapper, the publisher and the Firestore rules.
- `impresion/` – Bluetooth thermal printer (`ImpresoraHelper`, printer selection/permissions/prefs); `util/LogoTermicoUtils` renders the logo for receipts. `ImpresoraHelper.construirTicket` builds raw ESC/POS bytes by hand and sends them over an RFCOMM (SPP) socket in 512-byte blocks with short pauses; long tickets rely on that chunking and Bluetooth gives no print confirmation.
- `util/` – `Config.DEBUG` (gate all logging on it), `ErroresFirestore`, `EstadoListaHelper` (loading/empty/error list states), `InsetsUtils`, `ManejaBack` (fragment back-stack handling).

**Firestore collections** used: `usuarios`, `carritos` (with `stock` and `movimientos` subcollections per cart), `inventario_maestro`, `ventas` (with `items`), `configuracion` (receipt config), `catalogo_publico`. Stock moves between master inventory and carts via transfer/assign dialogs (`TransferirStockDialogFragment`, `EnviarACarritoDialogFragment`), so changes to stock logic usually touch both `InventarioRepository` and `CarritosRepository`/`VentasRepository`.

**Stock and sales rules (span several files).**
- Prices are frozen per cart in `carritos/{id}/stock/{sku}` as `precio_base_congelado` / `precio_compra_congelado`. Sales read the frozen values, never the master. `InventarioRepository.transferirStockACarrito` (a transaction) decides them through `PreciosEnvio.resolver`: a new product takes the master prices; a cart with 0 units takes the master prices without asking; a cart with units at another `precio_base` aborts the transaction (a private `RuntimeException`, so the SDK does not retry it) and `EnvioCallback.onPrecioDistinto` makes the admin choose (`PreguntaPrecioEnvio`). The choice comes back as a `PreciosEnvio.Decision`: `mantener()` keeps both cart prices, `actualizarA(precioMostrado)` applies the master prices only if the master `precio_base` still equals the price shown, otherwise it asks again. With equal base prices the cart keeps its cost (only filled if missing). `descuento_max` and `nombre_producto` are always copied from the master. `actualizarProducto` does not change frozen prices, except that it fills `precio_compra_congelado` where it is missing or 0.
- `VentasRepository.crearTicket(ventaId, items, callback)` is one idempotent transaction. The id comes from the client (`nuevoIdVenta()`) and is reused on every retry. The transaction first reads `ventas/{ventaId}`: if it exists and belongs to the user it writes nothing and reports success (this needs the `allow get ... resource == null` rule). Otherwise it sums quantities per product (`ReglasVenta.sumarPorProducto`, so two lines of the same product are checked and decremented together), checks `cantidad_disponible`, rejects a price below `precio_base_congelado`, decrements the cart stock, writes `ventas/{id}` plus one `ventas/{id}/items/{000,001,...}` doc per line (fixed ids), and one `VENTA` movement per product. Item docs repeat `vendedor_id`, `carrito_id`, `fecha` and the profit fields so that collection-group queries work. Each new query shape on `ventas` or `items` needs a matching entry in `firestore.indexes.json`.
- `VenderFragment` keeps `ventaPendienteId` until success or a real change to the ticket, and a `procesando` flag that disables Cobrar and every ticket edit. After an `UNAVAILABLE`/`DEADLINE_EXCEEDED` error the id is saved on disk (`VentaSinConfirmar`, per uid). Before any ticket edit, and when the Vender screen is opened again, `VentasRepository.comprobarVenta` asks the server (`Source.SERVER`) whether that sale exists: if yes it is shown as registered, if not the id is dropped, and if offline editing stays blocked. Without this, editing the ticket after a lost response could charge the same sale twice.
- Vendor profit is `subtotal - cantidad * precio_base`; company profit is `cantidad * precio_base`. Amounts are rounded to 2 decimals by hand at every step.
- `anularVenta` sets `anulada:true` and returns the units to the cart, summed per product (a vendor can only cancel same-day sales from their own current cart; an admin can cancel any same-day sale). If the product was already withdrawn from the cart, a vendor gets an error and the admin's cancellation returns the units to `inventario_maestro.stock_almacen` in the same transaction, so units are never lost. It writes one `ANULACION` movement per product. Voided sales stay in `ventas`, and `anularVenta` does not touch their `items` docs (the rules forbid it), so `items` carry no `anulada` flag. Reports exclude voided tickets client-side: `CorteDiarioRepository`, `HistorialRepository` and `corte/HistorialVendedorRepository` check `anulada` on the `ventas` docs, and `ProductosVendidosRepository` also queries the voided `ventas` of the same date range and drops items whose `ticket_id` is in that set. `CorteDiarioRepository.obtenerTopGananciaExtra` does the same with today's voided `ventas` and pages through `items` (ordered by `ganancia_vendedor`) until it has N non-voided ones. The pure logic for these three lives in `corte/AgregadorReportes` (unit-tested). The seller's own history (`vendedor/HistorialVendedorRepository`) does list them; the invoice views show an "anulada" notice. New aggregations must decide this explicitly.
- Every stock change in a cart writes a `carritos/{id}/movimientos/{movId}` doc **inside the same transaction**: `tipo` (`VENTA`, `ANULACION`, `ENVIO`, `RETIRO`), `producto_id`, `nombre_producto`, `cantidad`, `antes`, `despues`, `uid`, `nombre`, `ref` (sale id), `timestamp` (`serverTimestamp`, the rules require `== request.time`). Extra fields: `al_almacen` (cancellation sent to the warehouse), `precio_cambiado`/`precio_anterior`/`precio_nuevo` and `descuento_anterior`/`descuento_nuevo` (on `ENVIO`). Sale and cancellation movements use fixed ids (`MovimientoStock.idVenta`/`idAnulacion`). Send and withdraw generate the id before the transaction and read it first: if it exists, a retry already applied the change and nothing is written. Only admins can read them (product history and "Historial del carrito" in `DetalleCarritoFragment`); movements are never updated or deleted. A new stock writer must add its movement and a `tipo` allowed by the rules.
- `retirarStockDeCarrito` deletes the cart stock doc and refuses if units would have nowhere to go (product missing from the master).
- Products are never deleted: `eliminarProducto` sets `activo:false` so sales history and stock already handed out stay valid.
- `ventas.fecha` is `yyyy-MM-dd` from `FechaUtils.fechaHoyISO()`, which uses the device time zone. `FechaUtils.fechaISO` and `rangoAnio` use `America/El_Salvador`, while `rangoDeHoy`, `rangoDia` and `rangoMes` use the device zone. Keep this in mind when comparing the string `fecha` with `timestamp` ranges.

**Gotchas.**
- The Firestore SDK retries a transaction up to 5 times on `ABORTED`, `FAILED_PRECONDITION`, `ALREADY_EXISTS` and every non-permanent code (`UNAVAILABLE`, `DEADLINE_EXCEEDED`, `INTERNAL`...), including after a commit that did reach the server but whose response was lost. Stock transactions must therefore be idempotent (read a marker doc first), and business errors thrown inside them should use a non-retried code (`OUT_OF_RANGE`, `INVALID_ARGUMENT`, `NOT_FOUND`, `PERMISSION_DENIED`) or a non-Firestore exception.
- `docs/verificacion-descuadre-stock.md` explains how to audit a cart's stock by hand in the Firestore console (duplicated tickets, duplicated items inside one ticket, voided sales).
- `HistorialVendedorRepository` exists twice with different jobs: `corte/` (admin, sales aggregated per seller) and `vendedor/` (the seller's own invoices).
- `MainActivity` is unused and not in the manifest. `LoginActivity` is the launcher.
- `CONTEXTO_CATALOGO.md` is an old snapshot of the catalog package taken from another branch. It is out of date (it says `despublicar` is missing, that the publisher uses `merge`, and that there are 11 fields); trust the code and the "Catálogo web" section below.

## Reglas del proyecto (Enertek)

Sin OkHttp ni Retrofit: usar HttpURLConnection. No agregar dependencias sin preguntar.

## Convenciones
- Patrón Repositorio con interfaces de callback (como VentasRepository). Estado de sesión en SessionManager (singleton).
- Textos en strings.xml, no hardcodeados. Colores de marca: rojo #D32F2F, blanco, negro.
- Roles: ADMIN y VENDEDOR en /usuarios. Las reglas de Firestore ya están en producción:
  solo AGREGAR bloques nuevos, nunca modificar los existentes.
- NO normalizar ni renombrar IDs de inventario_maestro ("01" y "1" son productos distintos).

## Catálogo web (subpaquete .catalogo)
- El Admin publica productos desde "Preparar producto para Catálogo web". Se publica uno por uno, no en lote.
- Fotos: se comprimen a WebP (800 px, ~100 KB) y se suben al Worker de Cloudflare con el token de Firebase.
  Worker: https://enertek-catalogo-api.facturawp2026.workers.dev (POST /upload?id=, POST /delete).
- Datos públicos en catalogo_publico/{id}: nombre, busqueda, categoria, marca, conectores, imagen (portada),
  imagenes[] (hasta 3, la primera es la portada; opcional al leer), disponibilidad ("disponible"/"agotado"),
  destacado, activo, orden, actualizado. NUNCA copiar precio_base, precio_compra ni stock.
  Las reglas de Firestore validan estos campos exactos (`catalogoPublicoValido`): al cambiar el esquema, actualizar primero las reglas.
- Despublicar = activo:false, sin borrar fotos.