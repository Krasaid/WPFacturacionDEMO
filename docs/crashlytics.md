# Crashlytics

Reporta a Firebase los cierres inesperados de la app. Solo el release recolecta; debug nunca, con o
sin emulador, y tampoco con `-PwpProduccion=true`.

## Qué se envía

Además del error y del modelo y la versión de Android del teléfono, que Crashlytics agrega solo:

| Dato | Valor | Dónde se fija |
|---|---|---|
| `app_version` | `versionName (versionCode)`, por ejemplo `2.0.0 (2)` | `ReporteFallos.configurar`, al arrancar |
| `rol` | `ADMIN` o `VENDEDOR`; vacío sin sesión | `SessionManager.iniciarSesion` |
| `carrito` | id del carrito activo (`cart_001`); vacío sin carrito | `SessionManager.iniciarSesion` |
| Usuario | uid de Firebase Auth; vacío sin sesión | `SessionManager.iniciarSesion` |

Nunca se envía el PIN, el usuario con el que se entra (`wilson.wp`), nombres ni datos de ventas. La app
no usa `Crashlytics.log` ni registra errores no fatales. El release lleva además el commit con que se
compiló (`version_control_info`, solo el hash).

## Cómo está apagado en debug

- `AndroidManifest.xml` declara `firebase_crashlytics_collection_enabled` con el valor de
  `manifestPlaceholders`: `false` en debug y `true` en release (`app/build.gradle`).
- `BuildConfig.REPORTAR_FALLOS` es `false` en debug: `util/ReporteFallos` no toca Crashlytics.
- Debug no sube archivos de mapeo (`mappingFileUploadEnabled false`). El release tampoco los
  necesita: no se minifica.

En debug el SDK igual se inicializa y guarda en el teléfono el fallo, pero no lo envía. Con
`adb shell setprop log.tag.FirebaseCrashlytics DEBUG`, logcat dice
"Crashlytics automatic data collection DISABLED by firebase_crashlytics_collection_enabled manifest flag".
El `google-services.json` de debug (paquete `.debug`) compila con el plugin: no hace falta
registrar `.debug` en la consola.

## Qué activar en la consola

Proyecto de producción, app Android `com.nexbytes.wpfacturaciondemo` (ya registrada):

1. Menú de la izquierda, **Crashlytics**. Si aparece "Habilitar Crashlytics", tocarlo.
2. La pantalla queda "esperando el primer fallo" hasta que llegue la prueba de abajo.
3. Opcional: **Alertas** de Crashlytics por correo para problemas nuevos (configuración del proyecto,
   Integraciones o Alertas, según la versión de la consola).

No hay que tocar reglas de Firestore ni registrar otra app.

## Prueba con el release

Con el release de la v2 en **un teléfono de prueba**, no en el de un vendedor. Va a producción:

1. Abrir la app con internet. Para ver `rol`, `carrito` y el uid en el reporte, iniciar sesión.
2. Con el teléfono por USB:

   ```sh
   adb shell am crash com.nexbytes.wpfacturaciondemo
   ```

   La app se cierra con `RemoteServiceException$CrashedByAdbException: shell-induced crash`. No hace
   falta código de prueba en la app. Esto se probó con la app de debug en el AVD (Android 16); con el
   release en un teléfono real no se probó. Si la app no se cierra, avisar: habría que agregar una
   forma de forzar el fallo.
3. Volver a abrir la app con internet: si el reporte no salió al cerrarse, sale al arrancar.
4. En la consola, a los pocos minutos, aparece el problema con `app_version = 2.0.0 (2)` y las demás
   claves. Para verlo en el teléfono:
   `adb shell setprop log.tag.FirebaseCrashlytics DEBUG` antes del paso 2, y luego
   `adb logcat -s FirebaseCrashlytics`.
5. Cerrar el problema en la consola para que no se confunda con uno real.
