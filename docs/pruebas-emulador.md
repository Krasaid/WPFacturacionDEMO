# Pruebas con el emulador de Firebase

Hay dos formas de usar los emuladores, y ninguna toca producción:

- **Pruebas manuales:** la app de debug en el AVD, con datos de prueba (primera sección).
- **Pruebas de stock automáticas:** ejercitan los repositorios reales de la app con varios usuarios
  a la vez (desde "Requisitos").

## Pruebas manuales en el AVD

### Cómo funciona

| Compilación | Paquete | Conecta con | Aviso en pantalla |
|---|---|---|---|
| Release | `com.nexbytes.wpfacturaciondemo` | Producción | Ninguno |
| Debug | `com.nexbytes.wpfacturaciondemo.debug` | Emuladores | Franja amarilla "MODO PRUEBA" |
| Debug con `-PwpProduccion=true` | `com.nexbytes.wpfacturaciondemo.debug` | **Producción** | Franja roja "PRODUCCIÓN" |

Debug nunca toca producción salvo que se pida al compilar. La franja de arriba dice a qué base
escribe la app de debug: amarilla, emulador; roja, base real. El modo se decide al compilar, así que
un `installDebug` sin el flag vuelve a dejar la app de debug en los emuladores.

Sin los emuladores encendidos, la app de debug abre pero no puede iniciar sesión.

### Pasos

Cada comando en su propia terminal, desde la raíz del repo:

```sh
# 1. AVD
~/Android/Sdk/emulator/emulator -avd wp_pruebas -gpu swangle_indirect

# 2. Emuladores de Firebase. Se queda abierto; Ctrl+C para apagarlos
firebase emulators:start --only firestore,auth --project demo-wpfacturacion

# 3. Datos de prueba. BORRA lo que haya en los emuladores
node scripts/seed-emulador.mjs

# 4. App de debug (va a los emuladores sin flags)
sh gradlew installDebug
```

Los emuladores no guardan datos al apagarse: al encenderlos otra vez, repetir el paso 3.

Para volver al estado inicial sin reinstalar:

```sh
node scripts/seed-emulador.mjs
adb shell pm clear com.nexbytes.wpfacturaciondemo.debug
```

`pm clear` borra la caché de Firestore del teléfono. Sin él, la app puede mostrar por un momento
datos de antes del seed.

**Teléfono real:** `adb reverse tcp:8080 tcp:8080`, `adb reverse tcp:9099 tcp:9099` y compilar con
`-PwpEmuladorHost=127.0.0.1`. Solo se aceptan `10.0.2.2`, `127.0.0.1` y `localhost`; con otro host la
app se cierra al abrir.

**Android Studio:** el botón Run compila debug sin flags, es decir, contra los emuladores.

### Debug contra producción

Solo para revisar algo con los datos reales. Todo lo que se haga escribe en la base real:

```sh
sh gradlew installDebug -PwpProduccion=true
```

Para volver a los emuladores, `sh gradlew installDebug`. No dejar `wpProduccion=true` en ningún
`gradle.properties`.

### Datos del seed

Usuarios, ambos con PIN `654321`:

| Usuario | Rol | Carrito |
|---|---|---|
| `admin` | ADMIN | |
| `vendedor` | VENDEDOR | Carrito Centro |

| Id | Producto | Base | Bodega | Centro | Mercado | Para probar |
|---|---|---|---|---|---|---|
| `01` | Cable USB-C 1m | 3.50 | 40 | 10 | 4 a 3.00 | Duplicado exacto. Enviar al Mercado pregunta el precio |
| `1` | Cable USB-C 1m | 3.50 | 15 | 3 | | "01" y "1" son productos distintos |
| `CAR-20` | Cargador rápido 20W | 8.00 | 20 | 5 | | Duplicado sin acento y en plural |
| `CAR-20B` | Cargadores Rapidos 20W | 8.50 | 6 | | 3 | Otro precio: fusionar pide elegir |
| `AUD-BT` | Audífono Bluetooth | 12.00 | 30 | 4 | | Duplicado "posible" |
| `AUD-BT2` | Audífono Bluetoth | 12.00 | 5 | | 2 | Una letra de diferencia |
| `FUN-A12` | Funda Samsung A12 | 4.00 | 25 | | 6 | Sin parecidos |
| `PIL-AA` | Pilas AA x4 | 2.25 | 0 | 12 | | Sin bodega |

Para cambiarlos, editar las listas al inicio de `scripts/seed-emulador.mjs`. El stock inicial no tiene
movimientos, igual que el stock anterior a la bitácora.

### Qué no se puede probar en modo prueba

- **Catálogo web:** sus pantallas exigen el proyecto real y muestran "Lectura bloqueada". Las fotos
  van a un Worker de Cloudflare que es producción y no tiene emulador. `CatalogoWorkerClient` además
  corta cualquier llamada antes de salir a la red.
- **Índices:** el emulador no los exige. Una consulta que pasa aquí puede fallar en producción si falta
  en `firestore.indexes.json`.

### Envío sin confirmar (F8)

Apagar `firebase emulators:start` simula perder la señal. Para simular que el commit sí llegó, antes de
tocar Reintentar se escribe a mano el movimiento con el id pendiente:

1. Admin, Inventario, Enviar a carrito, 3 unidades. Antes de tocar Enviar, apagar Firebase (Ctrl+C).
2. A los 15 s aproximadamente sale el aviso. Carrito y cantidad quedan bloqueados y el botón dice
   Reintentar. Si se cancela y se vuelve a abrir, Enviar sigue desactivado.
3. Encender Firebase y correr el seed. La app tarda hasta 30 s en reconectarse.
4. Ver el id pendiente:

   ```sh
   adb shell run-as com.nexbytes.wpfacturaciondemo.debug \
       cat shared_prefs/prefs_envio_sin_confirmar.xml
   ```

5. Para simular el commit, crear el documento (cambiar `ID`):

   ```sh
   curl -X POST -H 'Authorization: Bearer owner' -H 'Content-Type: application/json' \
     'http://127.0.0.1:8080/v1/projects/demo-wpfacturacion/databases/(default)/documents/carritos/cart_001/movimientos?documentId=ID' \
     -d '{"fields":{"tipo":{"stringValue":"ENVIO"}}}'
   ```

| Paso 5 | Acción | Resultado |
|---|---|---|
| Hecho | Reintentar | Éxito. El stock no cambia |
| Hecho | Cancelar y abrir otra vez | "El envío anterior de 3 de … sí se aplicó". El diálogo se cierra |
| Sin hacer | Reintentar | Se envían las 3, una sola vez |
| Sin hacer | Cancelar y abrir otra vez | Enviar queda activo |

### Venta sin confirmar

Cualquier error al cobrar que no sea un rechazo definitivo deja la venta "sin confirmar": permiso
denegado, datos inválidos (precio), stock insuficiente o producto inexistente. Ese ticket no se
puede cambiar hasta saber si la venta se guardó, y Cobrar repite la misma venta sin descontar dos
veces.

Apagar `firebase emulators:start` al tocar Cobrar no sirve: el apagado espera a que termine la venta
en curso. Para perder la respuesta se usa `scripts/puente-corte.py`. El emulador real escucha en 8081
y el puente atiende el 8080, que es donde lo busca la app. Al ver el commit de la venta, el puente lo
reenvía, descarta la respuesta y se cierra.

```sh
# Terminal 1: emuladores en 8081 (no en 8080)
firebase emulators:start --config firebase.puente.json --only firestore,auth --project demo-wpfacturacion
# Terminal 2: el puente, que se corta en el próximo cobro
python3 scripts/puente-corte.py --cortar
# Terminal 3: el seed pasa por el puente
node scripts/seed-emulador.mjs
```

1. Entrar como `vendedor`, poner 1 Audífono Bluetooth en el ticket y tocar Cobrar. El puente imprime
   "Commit de la venta visto" y se cierra.
2. A los pocos segundos sale "No se pudo confirmar la venta", con el texto "No llegó la confirmación
   del servidor…".
3. Tocar otro producto: "Sin conexión. Espera a tener señal…". El ticket no cambia.
4. Volver a abrir el puente sin `--cortar` y tocar Cobrar: el ticket se limpia y la venta no se repite.
   La venta que el teléfono no confirmó ya está en el emulador: se comprueba con
   `curl -H 'Authorization: Bearer owner' 'http://127.0.0.1:8081/v1/projects/demo-wpfacturacion/databases/(default)/documents/ventas'`.

Si en el paso 4 sale "No se pudo cargar la factura", la venta igual quedó registrada. Está anotado en
`docs/pendientes.md`.

### `google-services.json` para `.debug`

El plugin de Google exige un cliente para el paquete de cada variante. `app/src/debug/google-services.json`
es una copia del cliente real con el paquete `.debug`: así compila sin registrar nada en la consola, y
release sigue usando `app/google-services.json` sin cambios.

Ese cliente no está registrado en Firebase. Con `-PwpProduccion=true`, la app de debug solo funciona si la
API key no está restringida por paquete. Para registrarlo de verdad (opcional, el modo prueba no lo necesita):

1. Consola de Firebase, proyecto `wpfacturacion-38e46`, Configuración del proyecto, Agregar app, Android.
2. Paquete: `com.nexbytes.wpfacturaciondemo.debug`.
3. Descargar el `google-services.json` y reemplazar `app/google-services.json`.
4. Borrar `app/src/debug/google-services.json`.

## Requisitos de las pruebas automáticas

- `firebase-tools`. La primera ejecución descarga el emulador de Firestore a `~/.cache/firebase`.
- `firestore.rules` en la raíz: copia de las reglas publicadas, comparada con la consola el
  7-nov-2026. Sin ese archivo, el emulador no arranca con esta configuración.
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

## Suite completa

`scripts/suite.sh` fija `ANDROID_SERIAL=emulator-5554`: aunque haya un teléfono conectado por USB, solo
instala y prueba en el AVD. A mano, con un teléfono conectado, hay que hacer lo mismo
(`export ANDROID_SERIAL=emulator-5554`) antes de `connectedDebugAndroidTest` o `installDebug`, que si no
usan todos los dispositivos.

```sh
bash scripts/suite.sh
```

Corre las pruebas JVM y las instrumentadas sobre el código actual, sin nada más abierto. El script:

- Detiene los daemons de Gradle de la versión del wrapper y muestra `free -h` al inicio y al final.
- Arranca `wp_pruebas` con `-gpu swangle_indirect -memory 2048`. El emulador sube a 2560 MB si el
  valor es menor que el mínimo de la imagen.
- Antes de las instrumentadas, comprueba que `adb` responde y que el AVD alcanza `10.0.2.2:8080` y
  `10.0.2.2:9099`. Si no, reintenta hasta 60 s y falla sin lanzarlas.
- Al terminar, aunque falle, apaga el AVD y Firebase y detiene Gradle.

Si ya hay un emulador encendido o los puertos 8080 o 9099 están ocupados, no empieza. Termina con
código 0 solo si ambas partes pasan. Los registros quedan en `build/suite/`.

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
  local, puerto y sin SSL. `Actor` lo repite antes de cada operación. El único otro puerto aceptado
  es el de un `PuenteFirestore` en `127.0.0.1`, que solo reenvía al emulador de Firestore.
- Auth no expone su host. Se exige clave falsa y haber pasado por `useEmulator`, y tras cada login
  el token debe venir con `alg: none`: uno firmado aborta la prueba.
- El seed usa `Bearer owner`, que solo existe en el emulador.
- El cleartext hacia los hosts locales está solo en `app/src/debug`. Release no lo incluye.

**Cuidado:** `firebase.json` declara las reglas. `firebase deploy` sin `--only` las publicaría en
producción. Para índices: `firebase deploy --only firestore:indexes`.

## Qué no cubren

- **F7 a mano:** no se puede reproducir en el AVD. La red del emulador no frena el tráfico a `10.0.2.2`, y
  con Firestore pausado las dos cargas del selector llegan juntas desde la caché. `SelectorCarritoTest`
  sí lo cubre: elige el segundo carrito entre las dos cargas desde el hilo principal y, si los
  "(tiene N)" ya llegaron, repite (hasta 10 veces). `raquetaF7EnvioAlCarritoEquivocado` solo documenta
  lo que hace el repositorio con el carrito que recibe.
- **Venta con respuesta perdida:** `VentaSinConfirmarTest` usa `PuenteFirestore`, un puente TCP dentro
  del teléfono hacia `10.0.2.2:8080` que se corta solo al ver el commit de una venta: antes de
  reenviarlo, después (la venta se guarda y la respuesta se pierde) o después y luego respondiendo
  `INTERNAL` a todo. Este último caso falla con la clasificación anterior (solo `UNAVAILABLE` y
  `DEADLINE_EXCEEDED` contaban como sin confirmar). Al apagar de verdad el emulador, el SDK da
  `UNAVAILABLE`.
- **F8:** no se puede perder una respuesta a voluntad. Se simula repitiendo un envío ya aplicado con
  el mismo id. Los diálogos se comprueban a mano (ver "Envío sin confirmar").
- **Respuesta perdida en el envío:** solo la venta pasa por `PuenteFirestore`. F8 se sigue
  simulando como arriba.
- **Venta concurrente al envío:** las operaciones salen a la vez, pero no se midió en cuántas
  rondas se solaparon realmente.
- **Dinero:** el invariante cuenta unidades, no importes.

## Pendientes

### `fix/uid-capturado-en-venta`

`crearTicket` lee `session.getUid()` en cada intento de la transacción, y el carrito se captura
al inicio. Si A cobra con mala señal, cierra sesión y B entra en ese teléfono, un reintento
usaría a B con el carrito de A. En un carrito compartido, la venta quedaría a nombre de B. Ya
existía antes de esta rama. El margen es de segundos: solo teórico. No se corrige aquí.

### `fix/mensajes-error-venta`

Estos rechazos son correctos, pero el usuario ve un error crudo o un mensaje que no dice la causa.
Mostrar un mensaje claro en cada caso:

- **Venta contra retiro o fusión:** si el stock se borra entre la lectura y el commit de una venta,
  la regla de `firestore.rules:144` responde `PERMISSION_DENIED`, que el SDK no reintenta. Ver
  `documentaVentaContraRetiroConcurrente`.
- **Dos anulaciones que chocan** (`firestore.rules:196`): también se vio denegada en el invariante,
  con las reglas de `ventas` en falso. Probablemente es el mismo mecanismo, pero no se reprodujo de
  forma aislada.
- **`anularVenta` de una venta ajena:** `VentasRepository.java:376` dice "No se pudieron leer los
  productos" cuando en realidad es `PERMISSION_DENIED` al leer los `items`, que un vendedor solo
  puede leer en sus ventas (`firestore.rules:209`).

### `reglas/blindaje-stock`

- Exigir un movimiento en cada cambio de `cantidad_disponible` (`existsAfter` + `antes`/`despues`).
- Restringir `ENVIO`, `RETIRO` y `FUSION` al ADMIN.
- Anulación solo el mismo día según la hora del servidor, con movimiento `ANULACION` obligatorio.

**Prerrequisito:** todos los teléfonos con versión >= `5829f44`.

### Reglas

- Un usuario inactivo puede cambiar su `debe_cambiar_pin`: esa rama de `usuarios/{userId}` no exige
  estado ACTIVO. Ver `ReglasFirestoreTest.inactivoNoPuedeCambiarSuPropioPerfil` (`@Ignore`).
- `ReglasFirestoreTest` documenta lo que las reglas permiten aunque no debería pasar.
