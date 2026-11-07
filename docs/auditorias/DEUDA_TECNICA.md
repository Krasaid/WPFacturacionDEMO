# Deuda técnica: WP Facturación

**Fecha:** 2026-11-07. **Código:** `main` en `310881f`, más los 3 archivos sin commit de herramientas de build. **Tipo:** solo lectura.

Las rutas parten de `app/src/main/java/com/nexbytes/wpfacturaciondemo/`. `F#` remite a `AUDITORIA_STOCK.md`; esos hallazgos no se repiten aquí.

**Pruebas ejecutadas:** las unitarias corrieron en una copia temporal fuera del repo: **393 pruebas, 0 fallos, 0 omitidas**, con AGP 9.5.1 y Gradle 9.6.0 del árbol de trabajo. Nada más se ejecutó: ni pruebas instrumentadas ni la app en un teléfono.

---

## 1. Resumen

La app está mejor de lo que sugiere su historia: stock, ventas y catálogo tienen buena protección, y las 393 pruebas unitarias pasan.
La deuda principal no está en esa lógica, sino en todo lo que la rodea: no se puede saber qué versión corre, qué falla en producción ni probar sin tocar datos reales.
**Primera deuda:** versionado y reporte de crashes (T3, T4). Hoy un fallo en producción es invisible y no se puede atribuir a una versión.
**Segunda deuda:** entorno de prueba y reglas en el repo (T1, T2). Hay 95 pasos de prueba manual que escriben en la base real.
**Tercera deuda:** los totales mensuales pueden quedar cortos sin aviso (T5): con más de 500 tickets al mes, unos 16 al día, faltan ventas en el reporte.

---

## 2. Tabla de hallazgos

Salvo indicación, la confianza es Alta. Severidad y riesgo se refieren a lo que le puede pasar al cliente.

| # | Área | Archivo:línea | Descripción | Riesgo real en producción | Sev. | Esf. | Clasificación |
|---|---|---|---|---|---|---|---|
| T1 | Entornos | `app/google-services.json`, `app/build.gradle:20-26` | Un solo proyecto de Firebase, sin flavors ni emulador | Cada prueba escribe en datos reales; una prueba puede alterar stock o ventas | Alta | M | **PAGAR YA** |
| T2 | Entornos | `firebase.json`, `docs/reglas-*.md` | Reglas fuera del repo, con 5 cambios dispersos en 3 documentos | Nadie puede saber qué reglas protegen la app; un despliegue mal hecho bloquea ventas | Alta | S | **PAGAR YA** |
| T3 | Build | `app/build.gradle:14-15` | Versión fija desde el primer commit | No se distingue qué teléfono tiene qué código, ni se detecta una app vieja | Alta | S | **PAGAR YA** |
| T4 | Errores | `app/build.gradle:36-51`, `util/Config.java:6` | Sin reporte de crashes y con 0 logs en release | Si la app se cierra sola, nadie se entera ni sabe por qué | Alta | S | **PAGAR YA** |
| T5 | Errores | `corte/HistorialRepository.java:43`, `corte/HistorialFragment.java:176`, `vendedor/HistorialVendedorRepository.java:30`, `vendedor/MiHistorialFragment.java:133`, `corte/HistorialVendedorRepository.java:23` | Los totales se suman sobre listas con `limit()` y sin aviso | Admin y vendedor ven ventas y ganancias menores a las reales | Alta | S | **PAGAR YA** |
| T6 | Ciclo de vida | `SessionManager.java`, `vendedor/VendedorHomeActivity.java:49`, `vendedor/VenderFragment.java:60-66` | La sesión vive solo en memoria; nada la recupera si Android mata el proceso | El vendedor vuelve a la app y no puede vender; el mensaje dice que falta un carrito | Alta | S | **PAGAR YA** |
| T7 | Pruebas | `vendedor/ItemTicket.java:40-74`, `vendedor/VentasRepository.java:107-170` | Descuentos, totales y ganancias de la venta sin ninguna prueba | Un cambio puede alterar cobros o ganancias sin que nada lo detecte | Alta | M | **PAGAR YA** |
| T8 | Arquitectura | `vendedor/ItemTicket.java:72-74`, `vendedor/VentasRepository.java:121`, `:128`, `vendedor/VenderFragment.java:410` | La pantalla y el ticket redondean distinto | El botón dice un monto y el ticket impreso otro, con 1 o 2 centavos de diferencia | Media | S | **PAGAR YA** |
| T9 | Errores | `AuthHelper.java:36` | Todo fallo de login dice "Usuario o PIN incorrecto" | Con mala señal, el vendedor cree que olvidó su PIN | Media | S | **PAGAR YA** |
| T10 | Errores | `vendedor/VenderFragment.java:98`, `admin/DetalleCarritoFragment.java:70`, `admin/EnviarACarritoDialogFragment.java:129`, `admin/TransferirStockDialogFragment.java:55`, `corte/ResumenDiarioFragment.java:143`, `:237`, `:360` | Errores de lectura sin mensaje | Lista o selector vacío sin explicación; "Enviar" no hace nada | Media | S | **PAGAR YA** |
| T11 | Seguridad | `admin/GestionUsuariosRepository.java:26`, `:77`, `res/values/strings.xml:194` | PIN temporal fijo y público en el código | Una cuenta nueva sin usar se abre con 123456 conociendo el usuario | Media | S | **PAGAR YA** |
| T12 | Impresión | `impresion/ImpresoraHelper.java:201` | Texto en UTF-8 sin seleccionar página de códigos (confianza Media) | Nombres con acento o ñ pueden salir ilegibles en el ticket | Media | S | CUANDO SE TOQUE |
| T13 | Seguridad | `vendedor/VentasRepository.java:190`, `:277`, `vendedor/DetalleFacturaDialogFragment.java:151`, `util/FechaUtils.java:121` | La fecha de venta y el límite para anular dependen del reloj del teléfono (confianza Media) | Reloj mal puesto: venta en otro día; se podría anular una venta vieja | Media | M | CUANDO SE TOQUE |
| T14 | Seguridad | `AuthHelper.java:47-48`, `admin/GestionUsuariosRepository.java:122` | `estado` solo se revisa al iniciar sesión | Un usuario desactivado sigue vendiendo hasta que se cierre la app | Media | M | CUANDO SE TOQUE |
| T15 | Ciclo de vida | `vendedor/VendedorHomeActivity.java:38`, `:125`, `vendedor/VenderFragment.java:38` | El ticket vive en el fragmento (ver F12) | Cambiar de pestaña o rotar borra el ticket armado, sin aviso | Media | M | CUANDO SE TOQUE |
| T16 | Entornos | `catalogo/CatalogoWorkerClient.java:28`, `:88` | Fotos servidas desde `r2.dev`, y esa URL queda en cada documento | Cloudflare puede limitar las peticiones; cambiar de dominio rompe el borrado de fotos | Media | M | CUANDO SE TOQUE |
| T17 | Documentación | `docs/*.md`, `CLAUDE.md`, `CONTEXTO_CATALOGO.md` | Documentos desactualizados o contradictorios | Diagnósticos o despliegues de reglas basados en datos falsos | Media | S | CUANDO SE TOQUE |
| T18 | Errores | `inventario/InventarioRepository.java:128`, y 21 sitios más | Mensajes crudos del SDK y 70 textos fuera de `strings.xml` | Mensajes en inglés o técnicos al vendedor | Baja | M | CUANDO SE TOQUE |
| T19 | Impresión | `impresion/ImpresoraHelper.java:83`, `:88`, `vendedor/DetalleFacturaDialogFragment.java:299` | Conexión y escritura sin tiempo límite propio (confianza Baja) | Factura bloqueada si la impresora se queda colgada | Baja | M | ACEPTABLE |
| T20 | Build | `app/build.gradle:37`, `gradle/libs.versions.toml:11` | BoM de Firebase 33.7.0, y una entrada 34.18.0 sin uso | Sin incidente conocido; más lejos de correcciones del SDK | Baja | M | CUANDO SE TOQUE |
| T21 | Build | `gradlew`, `.gitignore`, `.idea/` | Build poco reproducible | Dos compilaciones pueden salir con herramientas distintas | Baja | S | CUANDO SE TOQUE |
| T22 | Seguridad | `AndroidManifest.xml:11-13`, `res/xml/backup_rules.xml` | `allowBackup=true` con reglas de plantilla | Datos de la app en la copia de Google del empleado | Baja | S | CUANDO SE TOQUE |
| T23 | Arquitectura | `MainActivity.java`, `admin/AsignarCarritoDialogFragment.java`, `vendedor/MisFacturasFragment.java` | Código y recursos muertos | Confunde al mantener; sin efecto al cliente | Baja | S | CUANDO SE TOQUE |
| T24 | Arquitectura | Ver detalle | Lógica repetida en 4 a 8 sitios | Un cambio se aplica en un sitio y se olvida en otro | Baja | M | CUANDO SE TOQUE |
| T25 | Arquitectura | `admin/EditarProductoPublicoActivity.java`, `vendedor/VenderFragment.java:95` | Firestore directo en 17 pantallas; una clase de 761 líneas | Solo cuesta más mantener | Baja | L | ACEPTABLE |
| T26 | Costos | `corte/HistorialRepository.java:57-61` | "Año" descarga todas las ventas del año | Lecturas evitables al abrir ese reporte | Baja | S | CUANDO SE TOQUE |
| T27 | Build | `app/build.gradle:20-26` | Release sin R8 | APK más grande y legible; sin secretos que proteger | Baja | M | ACEPTABLE |
| T28 | Seguridad | `inventario/InventarioRepository.java:420`, `vendedor/VentasRepository.java:166-168` | Costos y margen en documentos que lee el vendedor | Solo visibles con una app modificada | Baja | L | ACEPTABLE |
| T29 | Seguridad | `admin/GestionUsuariosRepository.java:77`, `:102`, `:116` | Alta de usuario en dos pasos; PIN olvidado solo se resuelve en la consola | Soporte manual ocasional | Baja | M | ACEPTABLE |
| T30 | Ciclo de vida | `vendedor/VendedorHomeActivity.java`, `admin/AdminHomeActivity.java` | `onBackPressed` sobrescrito | Puede dejar de funcionar al subir `targetSdk` | Baja | S | CUANDO SE TOQUE |
| T31 | Impresión | `impresion/ImpresoraHelper.java:167` | El ticket imprime el id del carrito | El cliente ve `cart_001` en vez del nombre | Baja | S | CUANDO SE TOQUE |

### Confirmación de lo que ya se sabía

| Dato conocido | Confirmado | Cuantificación |
|---|---|---|
| Versión fija | Sí | `1` / `"1.0"` desde `659d48a`, a lo largo de 45 commits de `app/src` en 5 fechas |
| Un solo proyecto | Sí | 1 proyecto, 0 flavors, 0 configuración de emulador, 95 pasos manuales (29 + 35 + 31) |
| `firestore.rules` ausente | Sí | 0 commits con el archivo en todo el historial |
| Segundo cliente | Sí | `com.nexbytes.wpfacturacion`, en un `google-services.json` sin cambios desde `659d48a`. Ningún código del repo lo usa |
| Ninguna pantalla distingue caché | **Casi** | 7 de 8 listeners no lo distinguen (ver F9). **El panel del catálogo sí:** marca la lectura como no verificada (`admin/CatalogoLecturaControlador.java:26-27`, `catalogo/FilaCatalogo.java:59`) |

---

## 3. Detalle por hallazgo

Todo el código citado se releyó antes de incluirlo.

### T1. Sin separación entre prueba y producción

`google-services.json` tiene un solo `project_id`. `app/build.gradle` no define flavors ni otro `applicationId` para debug, y no existe configuración de emulador. Por eso, una compilación de debug escribe en la base real.

Las guías `docs/pruebas-telefono-*.md` suman 95 pasos de venta, envío, retiro y fusión. Los productos de prueba además quedan para siempre, porque la app nunca borra productos (`docs/pruebas-telefono-fusion.md:15`). Las reproducciones F1 a F14 tienen el mismo problema.

### T2. Reglas fuera del repo

`firebase.json` solo declara índices. Las reglas viven en la consola. En `docs/` hay 5 cambios: 2 bloques nuevos y 3 que modifican bloques existentes (`docs/reglas-blindaje-ventas.md:222`, `docs/reglas-fusion-duplicados.md:131`, `docs/reglas-mis-articulos.md:61`). Ningún documento dice cuáles se aplicaron.

El orden importa: `docs/reglas-blindaje-ventas.md:261` advierte que, sin esas reglas, ningún vendedor puede cobrar. Sin el archivo en git no hay historial ni manera de comparar, y varias conclusiones de `AUDITORIA_STOCK.md` quedaron abiertas por esto.

### T3. Versión fija

`app/build.gradle:14-15` no cambia desde el primer commit. Todos los APK dicen 1.0, y ningún documento guarda la versión (ver F11). No hay tags, y `/app/release/` está ignorado.

### T4. Sin reporte de crashes

Las dependencias de Firebase son solo Firestore y Auth. Los 33 `Log` del código están condicionados a `Config.DEBUG`, así que en release no queda ninguno. No hay `UncaughtExceptionHandler`. Un cierre inesperado solo se conoce si el vendedor lo cuenta.

Agregar un servicio de crashes requiere una dependencia nueva, y `CLAUDE.md` pide preguntar antes.

### T5. Totales sobre listas con límite

`HistorialRepository.obtenerFacturas` (:39-44) pide 500 ventas ordenadas de la más nueva a la más vieja, y `pintarTotalesDesdeLista` (`HistorialFragment.java:176`) suma esa lista. Con más de 500 ventas en el mes, **se pierden las primeras del mes, sin aviso**.

| Reporte | Límite | ¿Avisa? | Se alcanza con |
|---|---|---|---|
| Historial admin, Mes | 500 ventas | **No** | ~16 tickets al día, sumando todos los carritos e incluyendo anuladas |
| Mis ventas del vendedor, Mes | 500 ventas | **No** | ~16 tickets al día de ese vendedor |
| Ventas por vendedor, Mes | 2000 ventas, sin `orderBy` | **No** | ~65 tickets al día |
| Items del historial | 3000 items | **No** | Algunas facturas salen sin detalle |
| Productos vendidos | 3000 items | Sí (`ProductosVendidosFragment.java:164`) | — |
| Mis artículos | 5000 items | Sí (`MisArticulosRepository.java:160`) | — |

El patrón correcto ya existe en los dos últimos. Esta deuda ya podría estar afectando los números: ver sección 7.

### T6. Sesión perdida al morir el proceso

`SessionManager` guarda todo en memoria. Solo se llena en el login, y `RouterActivity` solo se usa al entrar.

Si Android mata la app en segundo plano y el usuario vuelve, se restaura `VendedorHomeActivity` (`:49`) sin revisar la sesión. Entonces:
- `VenderFragment` ve `carritoId == null` y muestra "Necesitas un carrito asignado para vender. Configúralo en Usuarios", un mensaje pensado para el admin.
- `verificarCarritoAsignado` termina sin hacer nada (`:64`).
- Para el admin, `AdminHomeActivity` sigue abierta con `rol == null`: el catálogo responde "sin permisos" (`:73`).

**No hay daño a datos:** `crearTicket` se detiene sin carrito. La salida es cerrar sesión e ingresar otra vez. En teléfonos con poca memoria puede pasar a diario.

**Cómo comprobarlo:** abrir la app, enviarla a segundo plano, ejecutar `adb shell am kill com.nexbytes.wpfacturaciondemo` y volver. No lo ejecuté.

### T7. Sin pruebas del dinero

| Paquete | Pruebas | % |
|---|---|---|
| Catálogo | 255 | 65% |
| Inventario | 65 | 17% |
| Mis artículos | 41 | 10% |
| Corte | 20 | 5% |
| Venta (`ReglasVenta`) | 11 | 3% |
| Ejemplo de plantilla | 1 | 0% |

Sin ninguna prueba:
- **`ItemTicket`:** descuentos y precio final. Solo aparece como dato auxiliar en `ReglasVentaTest`.
- **`crearTicket`:** subtotales, ganancias y costo, dentro de la transacción de Firestore (`:107-170`), lo que impide probarlos en la JVM.
- **`anularVenta`.**
- **`ImpresoraHelper.construirTicket`:** lo que recibe el cliente.
- **`FechaUtils`:** rangos de los cortes.

Las 16 pruebas instrumentadas son del catálogo (12), tema visual (3) y plantilla (1). Ninguna cubre un flujo de venta. Tampoco hay CI: no existe `.github/`.

### T8. Monto del botón distinto al ticket

La pantalla suma `getPrecioFinal() * cantidad` sin redondear el precio unitario (`ItemTicket.java:73`). La venta redondea primero el unitario y luego multiplica (`VentasRepository.java:121`, `:128`).

| Precio | Descuento | Cant. | Botón Cobrar | Ticket guardado |
|---|---|---|---|---|
| $9.99 | 15% | 7 | $59.44 | **$59.43** |
| $7.25 | 15% | 4 | $24.65 | **$24.64** |

Lo que vale es el monto guardado, pero el vendedor cobra el del botón. La misma diferencia aparece en la línea "Subtotal" del ticket en pantalla. `TicketAdapter.java:78` además aplica el descuento mientras dibuja la fila: es una regla de negocio dentro de un adaptador.

### T9. Login con un solo mensaje

`AuthHelper.java:36` convierte cualquier fallo en "Usuario o PIN incorrecto": sin red, tiempo agotado, demasiados intentos, o PIN realmente malo. El login necesita red. Tras reiniciar la app sin señal, el vendedor verá un error que no corresponde.

### T10. Errores que no se muestran

- **`VenderFragment.java:98` y `DetalleCarritoFragment.java:70`:** ante un error del listener, `return` sin mensaje. `MiCarritoFragment` sí lo muestra con la misma consulta.
- **Selectores:** `EnviarACarritoDialogFragment.java:129`, `TransferirStockDialogFragment.java:55`, `CrearUsuarioDialogFragment.java:115` y `EditarUsuarioDialogFragment.java:148` no tienen `addOnFailureListener`. El selector queda vacío y Enviar hace `return` (`EnviarACarritoDialogFragment.java:76`).
- **`ResumenDiarioFragment.java`:** `:143` (chips de carritos), `:237` (vendedores del carrito), `:360` (desglose) sin manejo de fallo.

### T11. PIN temporal fijo

**Cómo funciona:** el PIN es la contraseña de Firebase Auth. La app no lo guarda, y el hash y la sal los gestiona Firebase. Eso está bien.

**El problema:** todos los usuarios nuevos nacen con `123456` (`GestionUsuariosRepository.java:26`), y `debe_cambiar_pin` solo lo hace cumplir la app (`RouterActivity.java:28`). Hasta su primer uso, la cuenta se abre con un PIN conocido.

### T12. Acentos en la impresora (confianza Media)

`escribirLinea` envía UTF-8 (`:201`) y ningún comando selecciona página de códigos. Muchas térmicas no interpretan UTF-8, y una "í" saldría como dos símbolos raros. Depende del modelo. Los textos fijos del ticket evitan acentos (`"Atendio: "`), pero los nombres de productos sí pueden tenerlos.

**Comprobación de 1 minuto:** imprimir un ticket con un producto con tilde o ñ. Si sale bien, este hallazgo se cierra.

### T13. Reloj del teléfono (confianza Media)

`ventas.fecha` sale del reloj del teléfono (`VentasRepository.java:190`), y `timestamp` del servidor. "Solo el mismo día" compara con ese reloj tanto en pantalla (`DetalleFacturaDialogFragment.java:151`) como en la transacción (`VentasRepository.java:277`).

Un reloj mal puesto guarda la venta en otro día. Cambiar la fecha del teléfono permitiría anular una venta vieja, salvo que las reglas lo impidan: no se pueden revisar. `FechaUtils` además mezcla zona del teléfono y de El Salvador: no tiene efecto mientras los teléfonos estén en esa zona.

### T14. Usuario desactivado

`estado` solo se lee en `cargarPerfil`. Desactivar no cierra la sesión activa. Tampoco se conoce si las reglas comprueban `estado`.

### T15. Ticket perdido

Cada cambio de pestaña crea un `VenderFragment` nuevo (`VendedorHomeActivity.java:38`, `:125`) y el ticket vive en un campo del fragmento (`VenderFragment.java:38`), sin `onSaveInstanceState`. La confirmación solo existe al salir con Atrás (`VendedorHomeActivity.java:142`). Consultar "Mi carrito" a mitad de una venta borra el ticket.

Ya existió un `TicketViewModel` (`fb816f9`), retirado en `ceae641` porque nunca llegó a producción. Se relaciona con F12.

### T16. Fotos en `r2.dev`

`PUBLIC_BASE_URL` apunta a `r2.dev`. [Cloudflare indica](https://developers.cloudflare.com/r2/buckets/public-buckets/index.md) que esa vía tiene límite de peticiones, es para desarrollo y que producción debe usar un dominio propio. Además, `keyDesdeUrl` (`:88`) solo acepta esa base: si se cambia el dominio, las URL ya guardadas dejan de poder borrarse.

### T17. Documentación desalineada

| Documento | Dice | Realidad |
|---|---|---|
| `docs/reglas-fusion-duplicados.md:146` | La "única llamada a `delete`" es la de retirar | Hay tres: `InventarioRepository.java:304`, `:499` y `FusionRepository.java:193` |
| `docs/reglas-blindaje-ventas.md:132` | La app todavía no escribe `FUSION` | Sí lo escribe (`FusionRepository.java:206`) |
| `docs/reglas-blindaje-ventas.md:199-203` | Lista de escrituras del admin al stock | Faltan fusión y baja de producto |
| `docs/verificacion-descuadre-stock.md:17`, `:107`, `:134`, `:146`, `:154` | "Código actual", "hoy" | Describen el estado anterior al blindaje |
| `CLAUDE.md` | Reglas: "solo AGREGAR bloques nuevos" | 3 documentos proponen modificar bloques (T2) |
| `CLAUDE.md` | "Textos en strings.xml, no hardcodeados" | 70 textos en el código (T18) |
| `CLAUDE.md` | `./gradlew assembleDebug` | En Linux falla: `gradlew` no tiene permiso de ejecución (T21) |
| `docs/reglas-mis-articulos.md:5` | "No se desplegó nada" | Sin fecha; no se sabe si sigue vigente |
| `HistorialRepository.java:56` | "sin descargar documentos" | Los descarga todos (T26) |
| `CONTEXTO_CATALOGO.md` | Estado del catálogo | Obsoleto (ya indicado en `CLAUDE.md`), 54 KB |

Tampoco hay `README`.

### T18. Mensajes crudos

Hay 22 sitios que pasan `e.getMessage()` al usuario, 9 de ellos en `InventarioRepository`. El traductor `ErroresFirestore` ya existe y se usa 18 veces, pero sobre todo en listas. `VentasRepository` tiene 10 textos en el código, y el catálogo la mayoría de los 70.

### T19. Impresión sin tiempo límite (confianza Baja)

`socket.connect()` y `write()` no tienen tiempo límite propio, y el diálogo no se puede cerrar mientras imprime (`DetalleFacturaDialogFragment.java:299`). Bluetooth termina por fallar si la impresora se apaga. Un bloqueo indefinido solo sería posible si queda conectada sin aceptar datos. Es teórico, y no consta en los reportes.

### T20. Dependencias

La app usa BoM 33.7.0 (Firestore 25.1.1, Auth 23.1.0). La [versión más reciente que pude confirmar](https://firebase.google.com/support/release-notes/android) es la 34.17.0, de julio de 2026. La 34.0.0 quitó los módulos KTX, que esta app Java no usa. No encontré problemas conocidos que afecten a esta versión, pero la búsqueda fue parcial.

`libs.versions.toml` declara `firebaseBom = 34.18.0` y un alias de `firebase-analytics` sin uso. `recyclerview` y `cardview` llegan solo por dependencia transitiva.

### T21. Build poco reproducible

- `gradlew` está en git como `100644`: `./gradlew` da "Permiso denegado".
- AGP 9.5.1 y Gradle 9.6.0 están sin commit. `HEAD` usa 9.3.3 y 9.5.0, y **no pude compilar con esas versiones**.
- Hay 11 archivos de `.idea/` en git.
- `.gitignore` no excluye `*.jks` ni `*.keystore`.
- `app/build.gradle` no define `signingConfig`: la firma depende de un paso manual.

### T22. Copia de seguridad

`allowBackup="true"` con reglas de plantilla, incluido un `TODO` en `data_extraction_rules.xml:8`. La copia automática incluye preferencias, caché de Firestore y `files/mis_articulos`.

### T23. Código muerto

| Elemento | Evidencia |
|---|---|
| `MainActivity` y `activity_main.xml` | Sin referencias; fuera del manifiesto |
| `AsignarCarritoDialogFragment` y `reasignarCarrito` | Sin referencias externas |
| `MisFacturasFragment` y la sobrecarga de `obtenerFacturasDelDia` que usa | Sin referencias externas |
| `fragment_placeholder.xml` | Sin referencias |
| `ItemStockCarrito.desdeLocal` | Sin llamadas |
| Sobrecargas de `SessionManager.iniciarSesion` con 2 y 4 argumentos | Sin llamadas |
| 96 de 633 textos de `strings.xml` (15%) | Búsqueda por nombre; revisar antes de borrar |
| `ExampleUnitTest`, `ExampleInstrumentedTest` | Plantilla |

`CatalogoFuenteSimulada` no se considera muerta: la usan las pruebas.

### T24. Duplicación

| Elemento | Copias |
|---|---|
| `getDb()` | 8 |
| `parseLongSeguro()` | 5 |
| `SimpleCallback` | 5 |
| Comparación con `Collator` | 5 |
| `normalizar()`, `cargarCarritos()`, `obtenerVendedoresAsignados()` | 4 cada uno |
| `"null".equals(...)` | 17 usos en 7 archivos: indica que en datos hay el texto `"null"` |
| Campo antiguo `vendedor_asignado_id` | 4 archivos |
| Dominio `@wpfacturacion.com` | 2 |

`HistorialVendedorRepository` existe dos veces con funciones distintas.

### T25 a T31

- **T25:** 17 pantallas acceden a Firestore directamente, contra la convención de repositorios. No conviene una reescritura; basta mover lo que se toque.
- **T26:** "Año" lee todas las ventas del año cada vez. "Mis artículos" ya resuelve lo mismo con agregaciones (`MisArticulosRepository.java:371`).
- **T27:** R8 desactivado. El código no contiene secretos: la clave de API de Firebase no lo es.
- **T28:** el documento de stock y los items llevan costo y ganancia neta de la empresa. La app no se los muestra al vendedor.
- **T29:** si falla el perfil, queda una cuenta de Auth sin perfil, y `asignarVendedorACarrito` (:116) no maneja errores. No hay recuperación de PIN porque el correo es ficticio; el admin debe usar la consola.
- **T30:** relevante solo al subir a `targetSdk` 36 o superior, por el gesto de "atrás" predictivo.
- **T31:** `Mis artículos` ya imprime el nombre del carrito; el ticket no.

---

## 4. Quick wins

Cambios S de severidad Media o Alta:

| # | Cambio | Sev. |
|---|---|---|
| T2 | Copiar las reglas publicadas al repo y declararlas en `firebase.json` | Alta |
| T3 | Versión automática o incremental en cada entrega | Alta |
| T4 | Reporte de crashes (**requiere tu aprobación:** es una dependencia nueva) | Alta |
| T5 | Avisar cuando un reporte alcanza su límite | Alta |
| T6 | Detectar sesión vacía al restaurar y recuperarla o volver al login | Alta |
| T8 | Usar el mismo redondeo en pantalla y al guardar | Media |
| T9 | Distinguir PIN incorrecto, sin conexión y demasiados intentos | Media |
| T10 | Mostrar el error en Vender, Detalle de carrito y selectores | Media |
| T11 | PIN temporal aleatorio, mostrado una vez | Media |
| T12 | Imprimir un ticket de prueba con acentos; corregir solo si falla | Media |
| T17 | Corregir las líneas falsas de la tabla de T17 | Media |

---

## 5. Orden sugerido de ramas

Una corrección por rama. Las primeras habilitan investigar y probar sin tocar producción.

| # | Rama | Cubre | Por qué en este orden |
|---|---|---|---|
| 1 | `chore/reglas-en-repo` | T2 | Sin riesgo y sin tocar la app; desbloquea puntos abiertos de stock y seguridad |
| 2 | `chore/entorno-pruebas` | T1 | Toda rama siguiente se prueba sin datos reales |
| 3 | `chore/versionado` | T3, parte de T21 | Cada entrega pasa a ser identificable |
| 4 | `feat/version-en-documentos` | F11 | Cruza incidentes con versión. Va después de 1 para revisar las reglas |
| 5 | `chore/reporte-crashes` | T4 | Requiere tu aprobación. Da visibilidad antes de cambios de comportamiento |
| 6 | `fix/sesion-restaurada` | T6 | Mayor impacto directo en la venta |
| 7 | `fix/reportes-con-limite` | T5 | Primero revisa el volumen real (sección 7) |
| 8 | `test/calculos-venta` | T7, T8 | Las pruebas y la corrección del redondeo van juntas |
| 9 | `fix/mensajes-login` | T9 | Pequeña e independiente |
| 10 | `fix/errores-silenciosos` | T10 | Pequeña e independiente |
| 11 | `fix/pin-temporal` | T11 | Pequeña; probar crear usuario y primer ingreso |
| 12 | `docs/alinear-documentacion` | T17 | Mejor al final, con el estado ya actualizado |

El resto se paga al tocar ese código.

---

## 6. Revisado y correcto

- **PIN:** sin guardar en el teléfono, en logs ni en Firestore. Lo gestiona Firebase Auth.
- **Logs:** los 33 condicionados a `Config.DEBUG`.
- **SharedPreferences:** solo MAC de impresora e id de venta sin confirmar, sin datos sensibles.
- **Cierre de sesión:** `signOut` y limpieza de `SessionManager`.
- **Permisos Bluetooth:** `BLUETOOTH` y `BLUETOOTH_ADMIN` hasta API 30, y `BLUETOOTH_CONNECT` pedido en tiempo de ejecución. `BLUETOOTH_SCAN` no hace falta: solo se usan dispositivos emparejados.
- **Manifiesto:** solo `LoginActivity` queda exportada. Sin tráfico HTTP sin cifrar.
- **Token del Worker:** ID token de Firebase, solo en memoria, por HTTPS, y se renueva ante un 401.
- **Listeners:** los 8 se retiran en `onStop` o `onDestroyView`.
- **Contexto:** `ImpresoraHelper` usa `getApplicationContext()`, y ningún singleton guarda una Activity.
- **Callbacks:** protegidos con `isAdded()` en lo revisado (97 usos).
- **Impresión:** construye antes de conectar, usa hilo propio, envía por bloques, cierra el socket en `finally`, distingue "no encontrada" de "interrumpida" y ofrece reintento manual.
- **Costos de Firestore:** con 3 usuarios no hay un problema real. Los listeners se cierran y las consultas están acotadas por fecha.
- **Índices:** presentes y con los `fieldOverrides` documentados.
- **Catálogo:** publicación con buena cobertura de pruebas y manejo de caché.
- **Lógica pura probada:** fusión, precios de envío, reportes y Mis artículos.

---

## 7. Puntos no concluyentes

| Punto | Por qué | Qué falta |
|---|---|---|
| **¿T5 ya está afectando?** | No consulté datos | En la consola, contar `ventas` por mes. Más de 500 confirma que hay totales cortos |
| **Reglas publicadas** | No están en el repo. Afecta a T11, T13, T14 y T28 | Copiarlas (T2) |
| **Acentos impresos (T12)** | Depende de la impresora real | Prueba de 1 minuto |
| **¿El Worker verifica rol ADMIN?** | Su código no está aquí. Si solo pide sesión, un vendedor podría borrar fotos con una app modificada | Revisar el Worker. Solo es posible en teoría, confianza Baja |
| **`com.nexbytes.wpfacturacion`** | Registrada, sin código en el repo | Revisar en la consola de Firebase |
| **Firma y custodia de la keystore** | Sin `signingConfig` ni datos en el repo. Si se pierde, no se puede actualizar sin desinstalar | Confirmar dónde está y si tiene copia |
| **Compilación de `HEAD`** | Las pruebas corrieron con AGP 9.5.1, no con 9.3.3 | Confirmar qué versión se usa para entregar |
| **Plan de Firebase y lecturas reales** | No hay datos de uso | Revisar el panel de uso |
| **Frecuencia de T6** | Depende de los teléfonos | Probar con `adb` y preguntar a los vendedores |
| **Vulnerabilidades de dependencias** | Solo comparé versiones; no hice análisis de seguridad | Revisión aparte, si interesa |
| **Conteos automáticos** | Textos sin uso y textos fijos salen de búsquedas por patrón | Ejecutar Android Lint para confirmar |
