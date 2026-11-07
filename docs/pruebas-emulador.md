# Pruebas de stock con el emulador de Firebase

Estas pruebas ejercitan los repositorios reales de la app con varios usuarios a la vez, sin
tocar producción.

## Requisitos

- `firebase-tools`. La primera ejecución descarga el emulador de Firestore a `~/.cache/firebase`.
- `firestore.rules` en la raíz. **Aún no tiene commit:** se agrega cuando se compare con la
  consola. Sin ese archivo, el emulador no arranca con esta configuración.
- Un AVD, o un teléfono que **no** sea de producción: las pruebas instalan la app de debug.

## Levantar un AVD

Sin ventana, en esta máquina funciona con `swangle_indirect`; con `swiftshader_indirect` el
emulador se cierra al arrancar.

```sh
~/Android/Sdk/emulator/emulator -avd wp_pruebas -no-window -no-audio -no-boot-anim \
    -no-snapshot -gpu swangle_indirect
```

Las imágenes con Play Store piden autorizar `adb` en pantalla la primera vez. Sin ventana se
puede ver con `adb emu screenrecord screenshot <carpeta>` y tocar con `adb emu event mouse x y 0 1`.

## Correr las pruebas

`gradlew` no tiene permiso de ejecución en git: en Linux, usar `sh gradlew` o `chmod +x gradlew`.

Todo, con N=1000:

```sh
firebase emulators:exec --only firestore,auth --project demo-wpfacturacion \
  "./gradlew connectedDebugAndroidTest"
```

`emulators:exec` levanta los emuladores, corre el comando y los apaga, sin conservar datos.
Se usa siempre un proyecto `demo-`: así no se puede tocar ningún recurso real.

Una sola clase, con parámetros:

```sh
firebase emulators:exec --only firestore,auth --project demo-wpfacturacion \
  "./gradlew connectedDebugAndroidTest \
   -Pandroid.testInstrumentationRunnerArguments.class=com.nexbytes.wpfacturaciondemo.emulador.InvarianteStockTest \
   -Pandroid.testInstrumentationRunnerArguments.invariante_n=200 \
   -Pandroid.testInstrumentationRunnerArguments.invariante_semilla=20261107"
```

| Argumento | Por defecto | Uso |
|---|---|---|
| `invariante_n` | 1000 | Operaciones |
| `invariante_semilla` | Hora actual | Genera la secuencia de operaciones |
| `invariante_hilos` | 4 | Hilos concurrentes |
| `invariante_lote` | 50 | Operaciones entre comprobaciones |
| `emulador_host` | `10.0.2.2` | En un teléfono real, `127.0.0.1` |

Teléfono real: antes de correr, `adb reverse tcp:8080 tcp:8080` y `adb reverse tcp:9099 tcp:9099`.

Para ver la tabla de resultados, antes `adb logcat -c` y después:

```sh
adb logcat -d -v raw -s WP_REPORTE:I WP_INVARIANTE:I
```

Si el invariante falla, ahí quedan la semilla, los problemas y la secuencia completa (`OP ...`).
La semilla fija la lista de operaciones, no el orden en que los hilos se intercalan: una falla
puede necesitar varias corridas para repetirse.

## Protección contra producción

- `EmuladorRunner` corre antes de cualquier prueba y **reemplaza** la instancia por defecto,
  porque la app arranca con `google-services.json`, es decir, con producción.
- `EntornoEmulador.exigir` comprueba instancia por defecto e inyectadas: proyecto `demo-`, host
  local, puerto y sin SSL. `Actor` lo repite antes de cada operación.
- Auth no expone su host. Se exige clave falsa y haber pasado por `useEmulator`, y tras cada login
  el token debe venir con `alg: none`: uno firmado aborta la prueba.
- El seed usa `Bearer owner`, que solo existe en el emulador.
- El cleartext hacia los hosts locales está solo en `app/src/debug`. Release no lo incluye.

**Cuidado:** `firebase.json` declara las reglas. `firebase deploy` sin `--only` las publicaría en
producción. Para índices: `firebase deploy --only firestore:indexes`.

## Qué no cubren

- **F7:** el error nace en el selector de la pantalla. La prueba comprueba su consecuencia, no el
  selector.
- **F8:** no se puede perder una respuesta a voluntad. Se simula repitiendo un envío ya aplicado.
- **Reintentos del SDK tras un commit con respuesta perdida:** no se reproducen en el emulador.
- **Venta concurrente al envío:** las operaciones salen a la vez, pero no se midió en cuántas
  rondas se solaparon realmente.
- **Dinero:** el invariante cuenta unidades, no importes.

## Pendientes

### `fix/uid-capturado-en-venta`

`crearTicket` lee `session.getUid()` en cada intento de la transacción, y el carrito se captura
al inicio. Si A cobra con mala señal, cierra sesión y B entra en ese teléfono, un reintento
usaría a B con el carrito de A. En un carrito compartido, la venta quedaría a nombre de B. Ya
existía antes de esta rama. El margen es de segundos: solo teórico. No se corrige aquí.

### `fix/venta-tras-retiro-mensaje`

Si un retiro o una fusión borra el stock durante una venta, la regla de `firestore.rules:144`
responde `PERMISSION_DENIED`. El vendedor ve el error crudo: mostrar un mensaje claro. Incluye la
variante de dos anulaciones que chocan (`firestore.rules:196`).

### `reglas/blindaje-stock`

- Exigir un movimiento en cada cambio de `cantidad_disponible` (`existsAfter` + `antes`/`despues`).
- Restringir `ENVIO`, `RETIRO` y `FUSION` al ADMIN.
- Anulación solo el mismo día según la hora del servidor, con movimiento `ANULACION` obligatorio.

**Prerrequisito:** todos los teléfonos con versión >= `5829f44`.

### `fix/envio-doble` (F8)

Envío doble por reintento manual. Ver `AUDITORIA_STOCK.md`, F8.

### `fix/selector-carrito` (F7)

Carrito equivocado al enviar: el error nace en el selector de la pantalla. Ver
`AUDITORIA_STOCK.md`, F7.

### Reglas

- Un usuario inactivo puede cambiar su `debe_cambiar_pin`: esa rama de `usuarios/{userId}` no exige
  estado ACTIVO. Ver `ReglasFirestoreTest.inactivoNoPuedeCambiarSuPropioPerfil` (`@Ignore`).
- Si el stock se borra entre la lectura y el commit de una venta, la regla responde
  `PERMISSION_DENIED`, que el SDK no reintenta. Ver `documentaVentaContraRetiroConcurrente`.
- Una anulación que choca con otra también se vio denegada en el invariante, con las reglas de
  `ventas` en falso. Probablemente es el mismo mecanismo, pero no se reprodujo de forma aislada.
- `ReglasFirestoreTest` documenta lo que las reglas permiten aunque no debería pasar.

### Prueba existente

`ThemeRenderingTest.java:184` falla también sin los cambios de esta rama (comprobado en `310881f`).
El `product()` de la prueba no define `isActivo()`, así que desde `52d8996` `InventarioAdapter` lo
pinta como producto inactivo. Parece una prueba desactualizada, no un error de la app.
