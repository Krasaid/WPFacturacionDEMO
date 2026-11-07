# Pendientes

Lo visto al trabajar en una rama y que no le correspondía corregir.

- **`crearProducto` tras una respuesta perdida:** el SDK reintenta, encuentra el producto que ya
  creó y responde "Ya existe un producto con el código…", aunque la creación sí se aplicó.
- **Pantallas restauradas fuera de las Home:** `fix/sesion-restaurada` cubre las dos Home. Si Android
  mata la app en `CambiarPinActivity`, `EditarProductoPublicoActivity` u otra pantalla secundaria,
  esa pantalla se restaura con la sesión vacía.
- **Agregar stock a bodega por reintento manual (v3):** `agregarStockAlmacen` y `reactivarYAgregarStock`
  generan el id en cada llamada, igual que el envío antes de `fix/envio-doble`. Si el commit llega y la
  respuesta se pierde, repetirlo a mano suma dos veces.
