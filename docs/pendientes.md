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
- **Factura tras una venta recuperada:** cuando el reintento de una venta sin confirmar responde "ya
  guardada", el SDK puede seguir creyéndose sin conexión unos segundos. La factura se lee de la caché,
  donde esa venta no está, y sale "No se pudo cargar la factura". Antes sale "Venta registrada" (toast
  de 3,5 s) con el ticket vacío; el error es un segundo toast. La venta está registrada y se ve en
  "Mis ventas". Se vio en el AVD con `scripts/puente-corte.py`. Va para la v3 (`docs/plan-versiones.md`).
- **Pantalla chica (360×640 dp):** en Vender, del ticket solo cabe una línea completa; el total y
  Cobrar sí se ven. En Mis artículos, la lista del corte del día mide unos 42 dp y muestra un producto
  a la vez. Ver `docs/capturas/v2/README.md`. Va para la v3 (`docs/plan-versiones.md`).
- **Plurales:** "1 tickets" (Mis artículos, Productos más vendidos) y "1 uds." (Productos más vendidos).
  Va para la v3.
