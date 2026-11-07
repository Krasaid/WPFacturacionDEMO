# Sesión restaurada tras morir el proceso

La sesión vive en memoria. Si Android mata la app en segundo plano y el usuario vuelve, la Home se
restaura con `SessionManager` vacío. Ahora la Home no restaura sus pantallas:

- **Hay usuario en FirebaseAuth:** se muestra el indicador de carga, se recarga el perfil y se vuelve
  a entrar. Las pantallas abiertas se pierden: el vendedor vuelve a Vender y el admin a Inventario.
- **No hay usuario:** va al login.
- **No se puede usar el perfil** (no existe, usuario inactivo, o no hay red ni copia en el teléfono):
  se cierra la sesión, se muestra el motivo y va al login.

Nunca debe verse "Necesitas un carrito asignado para vender" por esta causa.

## Cómo comprobarlo con `adb shell am kill`

`am kill` no se puede usar desde una prueba instrumentada, porque mataría también a la prueba.
`SesionRestauradaTest` simula el caso con `recreate()` y la sesión vacía. Esta comprobación manual
es la que mata el proceso de verdad.

Hacerlo en un teléfono de prueba con un usuario con carrito asignado:

1. Abrir la app e iniciar sesión como vendedor, en la pestaña Vender.
2. Enviarla a segundo plano y matar el proceso:

   ```sh
   adb shell input keyevent KEYCODE_HOME
   adb shell am kill com.nexbytes.wpfacturaciondemo.debug
   adb shell pidof com.nexbytes.wpfacturaciondemo.debug
   ```

   `pidof` no debe devolver nada. Si devuelve un número, la app no estaba en segundo plano: repetir.
3. Volver a la app desde recientes.
4. Debe verse el indicador de carga y luego Vender con el carrito. No debe aparecer el aviso del
   carrito ni pedir el PIN.
5. Repetir con un administrador: debe volver a Inventario y "Catálogo web" debe abrir sin el aviso
   de permisos.
6. Cerrar sesión, repetir los pasos 2 y 3: debe aparecer el login.
