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
- Firestore indexes live in `firestore.indexes.json` (referenced by `firebase.json`); deploy with `firebase deploy --only firestore:indexes`. There are no committed Firestore security rules.

No lint/format tooling is configured beyond Android's defaults. `google-services.json` is required by the google-services plugin; `WPApplication` falls back to hardcoded `FirebaseOptions` if auto-init fails.

Build quirks: the Gradle daemon is pinned to JDK 25 (`gradle/gradle-daemon-jvm.properties`, auto-provisioned via foojay) while app code compiles at Java 11. The Firebase BoM version is hardcoded in `app/build.gradle` (33.7.0); the `firebaseBom` entry in `libs.versions.toml` is unused, so bump it in `app/build.gradle`.

## Architecture

**Auth and routing.** Login is username + PIN: `AuthHelper` appends the fixed domain `@wpfacturacion.com` to build an email for Firebase Auth (PIN = password), then loads the profile from `usuarios/{uid}` (`estado` must be `ACTIVO`; fields `rol`, `nombre`, `carrito_activo_id`, `debe_cambiar_pin`). The profile goes into the `SessionManager` singleton. `RouterActivity` dispatches: no session → `LoginActivity`; `debe_cambiar_pin` → `CambiarPinActivity`; role `ADMIN` → `admin/AdminHomeActivity`; otherwise `vendedor/VendedorHomeActivity`. Two role-specific UI trees therefore exist side by side.

**Packages by feature.** Each uses the same layering: Fragment/Activity → `*Repository` (direct Firestore access, callback-based, no DI) → plain model classes.
- `admin/` – admin home with fragments: inventory, carts (carritos), users, cut-off reports host, receipt config, public catalog. Users are managed via `GestionUsuariosRepository`.
- `vendedor/` – seller UI: sell (`VenderFragment`), my cart stock, invoices (`FacturaRepository`, `VentasRepository`), history.
- `corte/` – daily cut-off ("corte diario") reporting: `CorteViewModel` + `CorteDiarioPagerAdapter` (ViewPager2 tabs) and repositories aggregating `ventas`. Date handling goes through `util/FechaUtils`.
- `inventario/` – shared inventory models/repository (master inventory vs. per-cart stock).
- `catalogo/` – public catalog pipeline (product prep, photo selection/processing, validators, Firestore mapper). Data sources are abstracted (`CatalogoFuenteLectura` with Firestore and simulated implementations) so logic is unit-testable; this is the only area with substantial unit tests (`app/src/test`). Preparation is local-first: drafts and photos are stored on disk (`getNoBackupFilesDir()/catalogo_preparaciones/v1/`, managed by `CatalogoPreparacionRepository`) and only `CatalogoPublicador.publicar` touches the network. It blocks (`Tasks.await`), so it must run on `CatalogoTrabajoLocal.IO`. It writes the whole `catalogo_publico/{id}` document with `set` (no merge); `despublicar` only sets `activo:false`. `CatalogoDocumentoMapper` rejects any document with fields outside its `CAMPOS_PUBLICOS` set, so a schema change must also update the mapper, the publisher and the Firestore rules.
- `impresion/` – Bluetooth thermal printer (`ImpresoraHelper`, printer selection/permissions/prefs); `util/LogoTermicoUtils` renders the logo for receipts. `ImpresoraHelper.construirTicket` builds raw ESC/POS bytes by hand and sends them over an RFCOMM (SPP) socket in 512-byte blocks with short pauses; long tickets rely on that chunking and Bluetooth gives no print confirmation.
- `util/` – `Config.DEBUG` (gate all logging on it), `ErroresFirestore`, `EstadoListaHelper` (loading/empty/error list states), `InsetsUtils`, `ManejaBack` (fragment back-stack handling).

**Firestore collections** used: `usuarios`, `carritos` (with `stock` subcollection per cart), `inventario_maestro`, `ventas` (with `items`), `configuracion` (receipt config), `catalogo_publico`. Stock moves between master inventory and carts via transfer/assign dialogs (`TransferirStockDialogFragment`, `EnviarACarritoDialogFragment`), so changes to stock logic usually touch both `InventarioRepository` and `CarritosRepository`/`VentasRepository`.

**Stock and sales rules (span several files).**
- Prices are frozen per cart: `InventarioRepository.transferirStockACarrito` (a transaction) copies `precio_base` and `precio_compra` from `inventario_maestro` into `carritos/{id}/stock/{sku}` as `precio_base_congelado` / `precio_compra_congelado`. Sales read the frozen values, never the master. `actualizarProducto` does not change them, except that it fills `precio_compra_congelado` where it is missing or 0.
- `VentasRepository.crearTicket` is one transaction: it checks `cantidad_disponible`, rejects a price below `precio_base_congelado`, decrements the cart stock, and writes `ventas/{id}` plus one `ventas/{id}/items/*` doc per line. Item docs repeat `vendedor_id`, `carrito_id`, `fecha` and the profit fields so that collection-group queries work. Each new query shape on `ventas` or `items` needs a matching entry in `firestore.indexes.json`.
- Vendor profit is `subtotal - cantidad * precio_base`; company profit is `cantidad * precio_base`. Amounts are rounded to 2 decimals by hand at every step.
- `anularVenta` sets `anulada:true` and returns the units to the cart (a vendor can only cancel same-day sales from their own current cart; an admin can cancel any same-day sale). Voided sales stay in `ventas`, and `anularVenta` does not touch their `items` docs (the rules forbid it), so `items` carry no `anulada` flag. Reports exclude voided tickets client-side: `CorteDiarioRepository`, `HistorialRepository` and `corte/HistorialVendedorRepository` check `anulada` on the `ventas` docs, and `ProductosVendidosRepository` also queries the voided `ventas` of the same date range and drops items whose `ticket_id` is in that set. `CorteDiarioRepository.obtenerTopGananciaExtra` does the same with today's voided `ventas` and pages through `items` (ordered by `ganancia_vendedor`) until it has N non-voided ones. The pure logic for these three lives in `corte/AgregadorReportes` (unit-tested). The seller's own history (`vendedor/HistorialVendedorRepository`) does list them; the invoice views show an "anulada" notice. New aggregations must decide this explicitly.
- Products are never deleted: `eliminarProducto` sets `activo:false` so sales history and stock already handed out stay valid.
- `ventas.fecha` is `yyyy-MM-dd` from `FechaUtils.fechaHoyISO()`, which uses the device time zone. `FechaUtils.fechaISO` and `rangoAnio` use `America/El_Salvador`, while `rangoDeHoy`, `rangoDia` and `rangoMes` use the device zone. Keep this in mind when comparing the string `fecha` with `timestamp` ranges.

**Gotchas.**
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