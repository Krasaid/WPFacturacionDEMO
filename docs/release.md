# Compilar y firmar el release

Toda APK de release se firma con la misma keystore. Android solo instala una actualización si la
firma coincide con la de la app instalada: con otra clave hay que desinstalar, y eso borra los datos
locales de la app en el teléfono.

## Dónde vive la keystore

- **Ruta:** `/home/krasaid/keystores/wpfacturacion-release.jks`
- **Alias:** `wpfacturacion`
- **Creada:** 7-nov-2026, para la v2
- **Sujeto del certificado:** `CN=NexBytes, OU=Desarrollo, O=NexBytes, L=Santa Ana, ST=Santa Ana, C=SV`
- **Huella SHA-256 del certificado:**
  `CA:13:F6:3E:8D:9B:F5:E5:A4:CF:03:E0:F3:D6:36:07:18:81:9C:BB:3A:9A:23:5C:1D:DA:62:36:36:C8:30:8D`

  `keytool -list -v` la muestra así. `apksigner` la muestra en minúsculas y sin dos puntos:
  `ca13f63e8d9bf5e5a4cf03e0f3d6360718819cbb3a9a235c1dda623636c8308d`.

La v2 es la primera versión firmada con esta llave. La versión anterior no lo está, así que se
reemplaza por reinstalación: se desinstala en cada teléfono y se instala la v2. Desde la v2, las
actualizaciones se instalan encima.

La keystore, `keystore.properties` y sus contraseñas nunca van al repositorio. `.gitignore` excluye
`keystore.properties`, `*.jks` y `*.keystore`.

## Configurar la firma

```sh
cp keystore.properties.example keystore.properties
```

Completar `keystore.properties`, o definir las variables de entorno. Si una clave está en ambos
lados, gana el archivo.

| `keystore.properties` | Variable de entorno | Valor |
|---|---|---|
| `storeFile` | `WP_KEYSTORE_FILE` | Ruta de la keystore. Relativa, parte de la raíz del proyecto |
| `storePassword` | `WP_KEYSTORE_PASSWORD` | Contraseña de la keystore |
| `keyAlias` | `WP_KEY_ALIAS` | Alias de la clave |
| `keyPassword` | `WP_KEY_PASSWORD` | Contraseña de la clave |

Si falta algún valor o no existe la keystore, el release falla con un mensaje que lo indica. Nunca
se firma con la clave debug. Las compilaciones de debug no necesitan nada de esto.

## Compilar

**Cada entrega sube `versionCode`** en `app/build.gradle`, de uno en uno y sin reutilizar números.
Android rechaza instalar una versión menor que la instalada, y la versión mínima de abajo compara
contra este número. `versionName` es el texto que ve la gente (la v2 es `"2.0.0"`).

En Linux, `gradlew` se ejecuta con `sh`; en Windows, `gradlew.bat`.

```sh
sh gradlew assembleRelease
```

La APK queda en `app/build/outputs/apk/release/app-release.apk`.

Comprobar la firma antes de entregarla. La huella debe ser la de arriba:

```sh
~/Android/Sdk/build-tools/37.0.0/apksigner verify --print-certs \
    app/build/outputs/apk/release/app-release.apk
```

## Versión mínima

El documento `configuracion/app` tiene el campo `version_minima`, de tipo número. Una app cuyo
`versionCode` sea menor muestra "Hay una nueva versión de la app. Pide al administrador que te la
instale para seguir vendiendo.", sin acceso a nada más.

Se crea una vez en la consola de Firestore, con valor inicial `2`. Para retirar una versión, subir
`version_minima` al `versionCode` que debe seguir funcionando. Hacerlo después de instalar esa
versión en todos los teléfonos, porque la app se bloquea en cuanto lo lee, y **solo fuera del horario
de venta**: el bloqueo llega al volver de segundo plano y se pierde el ticket en curso.

- **Cuándo se comprueba:** después del login y al volver a primer plano. Un teléfono que lleva
  abierta la app sigue funcionando hasta que vuelve de segundo plano.
- **Cuándo no bloquea:** si no se puede leer (sin red) o si el documento o el campo no existen, o el
  valor no es un número. Lee siempre del servidor, nunca de la caché.
- **Solo aplica desde la v2:** las versiones anteriores no tienen esta comprobación.

## Respaldo

Guardar **fuera de la laptop** una copia de la keystore y de sus contraseñas, y comprobar que la
copia abre. Las contraseñas van en un lugar distinto al de la keystore.

Si la keystore o sus contraseñas se pierden, no se puede volver a firmar con esa clave: habrá que
desinstalar la app en todos los teléfonos para instalar la siguiente versión.

## Día de reinstalación de la v2

Hacer esto en cada teléfono, en orden. Si un paso falla, no pasar al siguiente: lo que no esté en
Firestore se pierde al desinstalar.

1. **Sacar evidencia.** Con la app aún instalada y el teléfono conectado por USB, guardar el
   resultado fuera del repositorio. Queda la versión instalada, sus fechas y la firma anterior:

   ```sh
   adb devices
   adb -s <serie> shell dumpsys package com.nexbytes.wpfacturaciondemo \
       > evidencia-<telefono>-<fecha>.txt
   ```

2. **Confirmar las ventas.** Abrir la app con internet y entrar a Vender: ahí se resuelve una venta
   que haya quedado sin confirmar. En la consola de Firestore, comprobar en `ventas` que están las
   últimas ventas de ese teléfono.
3. **Vaciar los borradores del catálogo.** Publicar o descartar cada borrador de "Preparar producto
   para Catálogo web". Solo existen en ese teléfono.
4. **Desinstalar e instalar la v2.** Usar la misma APK en todos, ya comprobada con `apksigner`:

   ```sh
   adb -s <serie> uninstall com.nexbytes.wpfacturaciondemo
   adb -s <serie> install app/build/outputs/apk/release/app-release.apk
   ```

5. **Probar.** Iniciar sesión y hacer una venta de prueba con un producto de prueba.
