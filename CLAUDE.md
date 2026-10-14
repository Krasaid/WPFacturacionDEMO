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

## Architecture

**Auth and routing.** Login is username + PIN: `AuthHelper` appends the fixed domain `@wpfacturacion.com` to build an email for Firebase Auth (PIN = password), then loads the profile from `usuarios/{uid}` (`estado` must be `ACTIVO`; fields `rol`, `nombre`, `carrito_activo_id`, `debe_cambiar_pin`). The profile goes into the `SessionManager` singleton. `RouterActivity` dispatches: no session → `LoginActivity`; `debe_cambiar_pin` → `CambiarPinActivity`; role `ADMIN` → `admin/AdminHomeActivity`; otherwise `vendedor/VendedorHomeActivity`. Two role-specific UI trees therefore exist side by side.

**Packages by feature.** Each uses the same layering: Fragment/Activity → `*Repository` (direct Firestore access, callback-based, no DI) → plain model classes.
- `admin/` – admin home with fragments: inventory, carts (carritos), users, cut-off reports host, receipt config, public catalog. Users are managed via `GestionUsuariosRepository`.
- `vendedor/` – seller UI: sell (`VenderFragment`), my cart stock, invoices (`FacturaRepository`, `VentasRepository`), history.
- `corte/` – daily cut-off ("corte diario") reporting: `CorteViewModel` + `CorteDiarioPagerAdapter` (ViewPager2 tabs) and repositories aggregating `ventas`. Date handling goes through `util/FechaUtils`.
- `inventario/` – shared inventory models/repository (master inventory vs. per-cart stock).
- `catalogo/` – public catalog pipeline (product prep, photo selection/processing, validators, Firestore mapper). Data sources are abstracted (`CatalogoFuenteLectura` with Firestore and simulated implementations) so logic is unit-testable; this is the only area with substantial unit tests (`app/src/test`).
- `impresion/` – Bluetooth thermal printer (`ImpresoraHelper`, printer selection/permissions/prefs); `util/LogoTermicoUtils` renders the logo for receipts.
- `util/` – `Config.DEBUG` (gate all logging on it), `ErroresFirestore`, `EstadoListaHelper` (loading/empty/error list states), `InsetsUtils`, `ManejaBack` (fragment back-stack handling).

**Firestore collections** used: `usuarios`, `carritos` (with `stock` subcollection per cart), `inventario_maestro`, `ventas` (with `items`), `configuracion` (receipt config), `catalogo_publico`. Stock moves between master inventory and carts via transfer/assign dialogs (`TransferirStockDialogFragment`, `EnviarACarritoDialogFragment`), so changes to stock logic usually touch both `InventarioRepository` and `CarritosRepository`/`VentasRepository`.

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