package com.nexbytes.wpfacturaciondemo.inventario;

import android.util.Log;

import androidx.annotation.Nullable;

import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Source;
import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.SessionManager;
import com.nexbytes.wpfacturaciondemo.WPApplication;
import com.nexbytes.wpfacturaciondemo.util.Config;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

public class InventarioRepository {

    private final FirebaseFirestore firestore;
    private final SessionManager sesion;

    public InventarioRepository() {
        this(firestorePorDefecto(), SessionManager.getInstance());
    }

    /** Permite indicar otra instancia de Firestore y otra sesión; la app usa el constructor sin argumentos. */
    public InventarioRepository(FirebaseFirestore firestore, SessionManager sesion) {
        this.firestore = firestore;
        this.sesion = sesion;
    }

    private static FirebaseFirestore firestorePorDefecto() {
        if (WPApplication.getInstance() != null) {
            WPApplication.getInstance().inicializarFirebase();
        }
        return FirebaseFirestore.getInstance();
    }

    private FirebaseFirestore getDb() {
        return firestore;
    }

    public interface SimpleCallback {
        void onExito();
        void onError(String mensaje);
    }

    public interface ProductosCallback {
        void onCambio(List<ProductoInventario> productos);
        void onError(Exception e);
    }

    /** Escucha en vivo — si el Admin agrega/edita desde otro dispositivo, la lista se actualiza sola. */
    public ListenerRegistration observarProductosActivos(ProductosCallback callback) {
        return getDb().collection("inventario_maestro")
                .whereEqualTo("activo", true)
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null) {
                        callback.onError(error);
                        return;
                    }
                    List<ProductoInventario> productos = new ArrayList<>();
                    if (snapshot != null) {
                        for (DocumentSnapshot doc : snapshot.getDocuments()) {
                            productos.add(ProductoInventario.desde(doc));
                        }
                    }
                    callback.onCambio(productos);
                });
    }

    /** Productos dados de baja (fusionados o eliminados), en vivo. */
    public ListenerRegistration observarProductosInactivos(ProductosCallback callback) {
        return getDb().collection("inventario_maestro")
                .whereEqualTo("activo", false)
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null) {
                        callback.onError(error);
                        return;
                    }
                    List<ProductoInventario> productos = new ArrayList<>();
                    if (snapshot != null) {
                        for (DocumentSnapshot doc : snapshot.getDocuments()) {
                            productos.add(ProductoInventario.desde(doc));
                        }
                    }
                    callback.onCambio(productos);
                });
    }

    /** Productos dados de baja (fusionados o eliminados), una sola lectura del servidor. */
    public void consultarProductosInactivos(ProductosCallback callback) {
        getDb().collection("inventario_maestro").whereEqualTo("activo", false)
                .get(Source.SERVER)
                .addOnSuccessListener(snapshot -> {
                    List<ProductoInventario> productos = new ArrayList<>();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        productos.add(ProductoInventario.desde(doc));
                    }
                    callback.onCambio(productos);
                })
                .addOnFailureListener(callback::onError);
    }

    /**
     * Reactiva un producto eliminado (igual que Reactivar) y suma unidades a su bodega, en una sola
     * transacción. No se usa con productos fusionados: su stock pasó al que se quedó. El id de
     * operación (reactivacion_id) evita sumar dos veces en un reintento del SDK.
     */
    public void reactivarYAgregarStock(String sku, long cantidad, SimpleCallback callback) {
        FirebaseFirestore db = getDb();
        DocumentReference ref = db.collection("inventario_maestro").document(sku);
        String operacionId = db.collection("inventario_maestro").document().getId();

        db.runTransaction(transaction -> {
            DocumentSnapshot producto = transaction.get(ref);
            if (operacionId.equals(producto.getString("reactivacion_id"))) return null;
            if (!producto.exists()) {
                throw new FirebaseFirestoreException(texto(R.string.fusion_no_encontrado, sku),
                        FirebaseFirestoreException.Code.INVALID_ARGUMENT);
            }
            String nombre = producto.getString("nombre") != null ? producto.getString("nombre") : sku;
            if (producto.getString("fusionado_en") != null) {
                throw new FirebaseFirestoreException(texto(R.string.reactivar_fusionado, nombre),
                        FirebaseFirestoreException.Code.INVALID_ARGUMENT);
            }
            Long sa = producto.getLong("stock_almacen");
            long antes = sa != null ? sa : 0;

            Map<String, Object> cambios = new HashMap<>();
            cambios.put("activo", true);
            cambios.put("eliminado_el", FieldValue.delete());
            cambios.put("reactivado_el", FieldValue.serverTimestamp());
            cambios.put("reactivacion_id", operacionId);
            cambios.put("stock_almacen", antes + cantidad);
            transaction.update(ref, cambios);
            transaction.set(MovimientosRepository.refMaestro(db, sku, operacionId),
                    MovimientosRepository.datosMaestro(sesion, MovimientoMaestro.REACTIVACION,
                            cantidad, antes, antes + cantidad, operacionId, null));
            return null;
        }).addOnSuccessListener(v -> callback.onExito())
          .addOnFailureListener(e -> callback.onError(e.getMessage()));
    }

    /**
     * Vuelve a activar un producto fusionado o eliminado. No devuelve stock: queda con el
     * stock_almacen que tenga (0 si fue fusionado). Quita las marcas de baja para que los reportes
     * no lo sigan sumando al otro producto, y deja reactivado_el.
     */
    public void reactivarProducto(String sku, SimpleCallback callback) {
        Map<String, Object> cambios = new HashMap<>();
        cambios.put("activo", true);
        cambios.put("fusionado_en", FieldValue.delete());
        cambios.put("fusionado_el", FieldValue.delete());
        cambios.put("eliminado_el", FieldValue.delete());
        cambios.put("reactivado_el", FieldValue.serverTimestamp());
        getDb().collection("inventario_maestro").document(sku)
                .update(cambios)
                .addOnSuccessListener(v -> callback.onExito())
                .addOnFailureListener(e -> callback.onError(e.getMessage()));
    }

    public void crearProducto(String sku, String nombre, double precioCompra, double precioBase, long stockInicial, long descuentoMax, SimpleCallback callback) {
        Map<String, Object> producto = new HashMap<>();
        producto.put("nombre", nombre);
        producto.put("precio_compra", precioCompra);
        producto.put("precio_base", precioBase);
        producto.put("activo", true);
        producto.put("stock_almacen", stockInicial);
        producto.put("descuento_max", descuentoMax);

        FirebaseFirestore db = getDb();
        DocumentReference ref = db.collection("inventario_maestro").document(sku);
        db.runTransaction(transaction -> {
                    DocumentSnapshot existente = transaction.get(ref);
                    if (existente.exists()) {
                        throw new FirebaseFirestoreException(
                                "Ya existe un producto con el código " + sku + " ("
                                        + existente.getString("nombre")
                                        + "). Usa otro código o edita el existente.",
                                FirebaseFirestoreException.Code.ALREADY_EXISTS);
                    }
                    transaction.set(ref, producto);
                    transaction.set(MovimientosRepository.refMaestro(db, sku, MovimientoMaestro.ID_CREACION),
                            MovimientosRepository.datosMaestro(sesion, MovimientoMaestro.CREACION,
                                    stockInicial, 0, stockInicial, null, null));
                    return null;
                })
                .addOnSuccessListener(v -> callback.onExito())
                .addOnFailureListener(e -> callback.onError(e.getMessage()));
    }

    public void consultarProductosActivos(ProductosCallback callback) {
        getDb().collection("inventario_maestro").whereEqualTo("activo", true)
                .get(Source.SERVER)
                .addOnSuccessListener(snapshot -> {
                    List<ProductoInventario> productos = new ArrayList<>();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        productos.add(ProductoInventario.desde(doc));
                    }
                    callback.onCambio(productos);
                })
                .addOnFailureListener(callback::onError);
    }

    /** Edita nombre/precio/descuentoMax. NO toca stock_almacen ni precio_base_congelado ya repartido en carritos. */
    public void actualizarProducto(String sku, String nombre, double precioCompra, double precioBase, long descuentoMax, SimpleCallback callback) {
        Map<String, Object> cambios = new HashMap<>();
        cambios.put("nombre", nombre);
        cambios.put("precio_compra", precioCompra);
        cambios.put("precio_base", precioBase);
        cambios.put("descuento_max", descuentoMax);

        getDb().collection("inventario_maestro").document(sku)
                .update(cambios)
                .addOnSuccessListener(v -> {
                    if (precioCompra > 0) {
                        propagarCostoACarritos(sku, precioCompra, callback);
                    } else {
                        callback.onExito();
                    }
                })
                .addOnFailureListener(e -> callback.onError(e.getMessage()));
    }

    /**
     * Rellena el costo en el stock de los carritos que aún no lo tienen.
     * No sobrescribe costos ya registrados: eso preservaría el histórico.
     */
    private void propagarCostoACarritos(String sku, double precioCompra, SimpleCallback callback) {
        FirebaseFirestore db = getDb();

        db.collection("carritos").get()
                .addOnSuccessListener(carritos -> {
                    List<DocumentSnapshot> lista = carritos.getDocuments();

                    if (lista.isEmpty()) {
                        callback.onExito();
                        return;
                    }

                    AtomicInteger pendientes = new AtomicInteger(lista.size());
                    AtomicInteger actualizados = new AtomicInteger(0);

                    for (DocumentSnapshot carrito : lista) {
                        DocumentReference refStock = db.collection("carritos")
                                .document(carrito.getId())
                                .collection("stock").document(sku);

                        refStock.get().addOnCompleteListener(task -> {
                            if (task.isSuccessful() && task.getResult().exists()) {
                                Double actual = task.getResult().getDouble("precio_compra_congelado");

                                if (actual == null || actual <= 0) {
                                    refStock.update("precio_compra_congelado", precioCompra);
                                    actualizados.incrementAndGet();
                                }
                            }

                            if (pendientes.decrementAndGet() == 0) {
                                if (Config.DEBUG) Log.d("WP_COSTO", "Costo propagado a " + actualizados.get() + " carrito(s)");
                                callback.onExito();
                            }
                        });
                    }
                })
                .addOnFailureListener(e ->
                        // El producto sí se guardó; solo falló la propagación
                        callback.onError("Producto guardado, pero no se pudo actualizar en los carritos"));
    }

    /**
     * Baja lógica: activo false y eliminado_el; nunca borra el documento (las ventas lo siguen
     * nombrando). Solo con 0 en bodega y 0 en todos los carritos, comprobado dentro de la
     * transacción, para que ningún producto quede inactivo con unidades. Los documentos de stock
     * que quedaron en 0 se borran de cada carrito con un movimiento RETIRO de 0 unidades.
     * El id de operación (eliminacion_id) evita que un reintento del SDK falle o repita.
     */
    public void eliminarProducto(String sku, SimpleCallback callback) {
        FirebaseFirestore db = getDb();
        DocumentReference refProducto = db.collection("inventario_maestro").document(sku);
        String operacionId = db.collection("inventario_maestro").document().getId();

        db.collection("carritos").get(Source.SERVER)
                .addOnSuccessListener(carritos -> db.runTransaction(transaction -> {
                    DocumentSnapshot producto = transaction.get(refProducto);
                    if (operacionId.equals(producto.getString("eliminacion_id"))) return null;
                    if (!producto.exists()) {
                        throw new FirebaseFirestoreException(texto(R.string.fusion_no_encontrado, sku),
                                FirebaseFirestoreException.Code.INVALID_ARGUMENT);
                    }
                    String nombre = producto.getString("nombre") != null ? producto.getString("nombre") : sku;
                    if (!Boolean.TRUE.equals(producto.getBoolean("activo"))) {
                        throw new FirebaseFirestoreException(texto(R.string.fusion_producto_inactivo, nombre),
                                FirebaseFirestoreException.Code.INVALID_ARGUMENT);
                    }

                    // Dónde quedan unidades; y en qué carritos hay un doc en 0 para limpiar
                    List<String> ubicaciones = new ArrayList<>();
                    Long sa = producto.getLong("stock_almacen");
                    if (sa != null && sa > 0) ubicaciones.add(texto(R.string.baja_unidades_bodega, sa));
                    List<DocumentSnapshot> carritosEnCero = new ArrayList<>();
                    for (DocumentSnapshot carrito : carritos.getDocuments()) {
                        DocumentSnapshot stock = transaction.get(carrito.getReference().collection("stock").document(sku));
                        if (!stock.exists()) continue;
                        Long cd = stock.getLong("cantidad_disponible");
                        if (cd != null && cd > 0) {
                            String nombreCarrito = carrito.getString("nombre") != null ? carrito.getString("nombre") : carrito.getId();
                            ubicaciones.add(texto(R.string.baja_unidades_carrito, cd, nombreCarrito));
                        } else {
                            carritosEnCero.add(carrito);
                        }
                    }
                    if (!ubicaciones.isEmpty()) {
                        throw new FirebaseFirestoreException(
                                texto(R.string.baja_con_unidades, nombre, String.join(", ", ubicaciones)),
                                FirebaseFirestoreException.Code.INVALID_ARGUMENT);
                    }

                    for (DocumentSnapshot carrito : carritosEnCero) {
                        transaction.delete(carrito.getReference().collection("stock").document(sku));
                        transaction.set(MovimientosRepository.ref(db, carrito.getId(),
                                        MovimientoStock.idBaja(operacionId, carrito.getId())),
                                MovimientosRepository.datos(sesion, MovimientoStock.RETIRO, sku, nombre, 0, 0, 0, null));
                    }

                    Map<String, Object> cambios = new HashMap<>();
                    cambios.put("activo", false);
                    cambios.put("eliminado_el", FieldValue.serverTimestamp());
                    cambios.put("eliminacion_id", operacionId);
                    transaction.update(refProducto, cambios);
                    return null;
                }).addOnSuccessListener(v -> callback.onExito())
                  .addOnFailureListener(e -> callback.onError(e.getMessage())))
                .addOnFailureListener(e -> callback.onError(e.getMessage()));
    }

    /**
     * Restock manual del almacén central (ej. llegó mercadería nueva del proveedor). El id del
     * movimiento se genera antes: un reintento que lo encuentra escrito no suma otra vez.
     */
    public void agregarStockAlmacen(String sku, long cantidadAAgregar, SimpleCallback callback) {
        FirebaseFirestore db = getDb();
        DocumentReference ref = db.collection("inventario_maestro").document(sku);
        DocumentReference refMovimiento = MovimientosRepository.refMaestro(db, sku,
                db.collection("inventario_maestro").document().getId());

        db.runTransaction(transaction -> {
            if (transaction.get(refMovimiento).exists()) return null;
            DocumentSnapshot producto = transaction.get(ref);
            if (!producto.exists()) {
                throw new FirebaseFirestoreException(texto(R.string.fusion_no_encontrado, sku),
                        FirebaseFirestoreException.Code.NOT_FOUND);
            }
            Long sa = producto.getLong("stock_almacen");
            long antes = sa != null ? sa : 0;
            transaction.update(ref, "stock_almacen", antes + cantidadAAgregar);
            transaction.set(refMovimiento, MovimientosRepository.datosMaestro(sesion, MovimientoMaestro.AGREGAR,
                    cantidadAAgregar, antes, antes + cantidadAAgregar, null, null));
            return null;
        }).addOnSuccessListener(v -> callback.onExito())
          .addOnFailureListener(e -> callback.onError(e.getMessage()));
    }

    public interface EnvioCallback {
        void onExito();
        /**
         * El carrito ya tiene unidades del producto a otro precio base. No se envió nada: preguntar al
         * admin y volver a llamar con {@link PreciosEnvio.Decision#actualizarA} (el precio que se le
         * mostró) o {@link PreciosEnvio.Decision#mantener}.
         */
        void onPrecioDistinto(double precioCarrito, double precioInventario);
        /** sinConfirmar: el envío pudo haberse aplicado; repetirlo con el mismo id es seguro. */
        void onError(String mensaje, boolean sinConfirmar);
    }

    public interface ComprobacionEnvioCallback {
        void onAplicado();
        void onNoAplicado();
        /** No se pudo preguntar al servidor (sin conexión u otro error): no se sabe. */
        void onSinRespuesta();
    }

    /** Id de un envío. Generarlo una vez por envío, no por intento: es lo que evita sumar dos veces. */
    public String nuevoIdEnvio(String carritoId) {
        return MovimientosRepository.nuevoId(getDb(), carritoId);
    }

    /** Pregunta al servidor, nunca a la caché, si el envío con ese id se aplicó. */
    public void comprobarEnvio(String carritoId, String operacionId, ComprobacionEnvioCallback callback) {
        MovimientosRepository.ref(getDb(), carritoId, operacionId).get(Source.SERVER)
                .addOnSuccessListener(doc -> {
                    if (doc.exists()) callback.onAplicado();
                    else callback.onNoAplicado();
                })
                .addOnFailureListener(e -> {
                    if (Config.DEBUG) Log.e("WP_STOCK", "No se pudo comprobar el envío " + operacionId, e);
                    callback.onSinRespuesta();
                });
    }

    /** Lanzada dentro de la transacción para cortarla sin escribir; el SDK no la reintenta. */
    private static final class PrecioDistintoException extends RuntimeException {
        final double precioCarrito;
        final double precioInventario;

        PrecioDistintoException(double precioCarrito, double precioInventario) {
            super("Precio del carrito distinto al del inventario");
            this.precioCarrito = precioCarrito;
            this.precioInventario = precioInventario;
        }
    }

    /**
     * Mueve stock del almacén a un carrito, de forma atómica, y deja el movimiento ENVIO.
     * Si un reintento, del SDK o del usuario, encuentra el movimiento ya escrito, el envío anterior
     * sí se aplicó: no se suma otra vez y se informa éxito.
     *
     * @param operacionId id del movimiento, de {@link #nuevoIdEnvio}. Repetir el mismo envío con el
     *                    mismo id; un id nuevo es otro envío.
     * @param decision respuesta del admin si el carrito tiene unidades a otro precio base; null en el
     *                 primer intento. Si hace falta decidir (o el inventario cambió desde que se
     *                 preguntó), no envía y llama a {@link EnvioCallback#onPrecioDistinto}.
     */
    public void transferirStockACarrito(String operacionId, String sku, String carritoId, long cantidad,
                                        @Nullable PreciosEnvio.Decision decision, EnvioCallback callback) {
        FirebaseFirestore db = getDb();
        DocumentReference refMaestro = db.collection("inventario_maestro").document(sku);
        DocumentReference refStockCarrito = db.collection("carritos").document(carritoId)
                .collection("stock").document(sku);
        DocumentReference refMovimiento = MovimientosRepository.ref(db, carritoId, operacionId);

        db.runTransaction(transaction -> {
            if (transaction.get(refMovimiento).exists()) {
                if (Config.DEBUG) Log.d("WP_STOCK", "Envío ya aplicado: " + refMovimiento.getId());
                return null;
            }
            DocumentSnapshot snapMaestro = transaction.get(refMaestro);
            DocumentSnapshot snapStockCarrito = transaction.get(refStockCarrito);

            if (!snapMaestro.exists()) {
                throw new FirebaseFirestoreException("Producto no encontrado",
                        FirebaseFirestoreException.Code.NOT_FOUND);
            }

            Long sa = snapMaestro.getLong("stock_almacen");
            long stockAlmacen = sa != null ? sa : 0;

            // OUT_OF_RANGE no lo reintenta el SDK (ABORTED sí, 5 veces)
            if (stockAlmacen < cantidad) {
                throw new FirebaseFirestoreException("Stock insuficiente en el almacén",
                        FirebaseFirestoreException.Code.OUT_OF_RANGE);
            }

            String nombreProducto = snapMaestro.getString("nombre");

            Long dm = snapMaestro.getLong("descuento_max");
            long descuentoMax = dm != null ? dm : 0;
            Long dmCarrito = snapStockCarrito.getLong("descuento_max");
            long descuentoCarrito = dmCarrito != null ? dmCarrito : 0;

            Long cd = snapStockCarrito.getLong("cantidad_disponible");
            long cantidadActualCarrito = snapStockCarrito.exists() && cd != null ? cd : 0;

            // El precio congelado del carrito solo cambia si el admin lo decide
            double baseCarrito = valor(snapStockCarrito.getDouble("precio_base_congelado"));
            double baseMaestro = valor(snapMaestro.getDouble("precio_base"));
            PreciosEnvio.Resultado precios = PreciosEnvio.resolver(snapStockCarrito.exists(), cantidadActualCarrito,
                    baseCarrito, valor(snapStockCarrito.getDouble("precio_compra_congelado")),
                    baseMaestro, valor(snapMaestro.getDouble("precio_compra")),
                    decision);
            if (precios.requiereDecision()) {
                throw new PrecioDistintoException(baseCarrito, baseMaestro);
            }

            // Descuento atómico del almacén central
            transaction.update(refMaestro, "stock_almacen", stockAlmacen - cantidad);
            transaction.set(MovimientosRepository.refMaestro(db, sku, refMovimiento.getId()),
                    MovimientosRepository.datosMaestro(sesion, MovimientoMaestro.ENVIO, cantidad, stockAlmacen,
                            stockAlmacen - cantidad, refMovimiento.getId(), carritoId));

            // Suma (o crea) el stock del carrito
            Map<String, Object> nuevoStock = new HashMap<>();
            nuevoStock.put("nombre_producto", nombreProducto);
            nuevoStock.put("precio_base_congelado", precios.getPrecioBase());
            nuevoStock.put("precio_compra_congelado", precios.getPrecioCompra());
            nuevoStock.put("cantidad_disponible", cantidadActualCarrito + cantidad);
            nuevoStock.put("descuento_max", descuentoMax);
            transaction.set(refStockCarrito, nuevoStock);

            Map<String, Object> movimiento = MovimientosRepository.datos(sesion, MovimientoStock.ENVIO, sku, nombreProducto,
                    cantidad, cantidadActualCarrito, cantidadActualCarrito + cantidad, null);
            movimiento.put("precio_cambiado", precios.isPrecioCambiado());
            if (precios.isPrecioCambiado()) {
                movimiento.put("precio_anterior", baseCarrito);
                movimiento.put("precio_nuevo", precios.getPrecioBase());
            }
            if (PreciosEnvio.cambiaDescuento(snapStockCarrito.exists(), descuentoCarrito, descuentoMax)) {
                movimiento.put("descuento_anterior", descuentoCarrito);
                movimiento.put("descuento_nuevo", descuentoMax);
            }
            transaction.set(refMovimiento, movimiento);

            return null;
        }).addOnSuccessListener(v -> callback.onExito())
          .addOnFailureListener(e -> {
              PrecioDistintoException precio = precioDistintoEn(e);
              if (precio != null) {
                  callback.onPrecioDistinto(precio.precioCarrito, precio.precioInventario);
              } else {
                  callback.onError(e.getMessage(), !esRechazoDefinitivo(e));
              }
          });
    }

    /**
     * Rechazos que seguro no escribieron nada. Con cualquier otro error el commit pudo llegar: el SDK
     * se rinde con el código del último intento, que no tiene por qué ser de red.
     */
    private static boolean esRechazoDefinitivo(Exception e) {
        if (!(e instanceof FirebaseFirestoreException)) return false;
        switch (((FirebaseFirestoreException) e).getCode()) {
            case OUT_OF_RANGE:
            case NOT_FOUND:
            case PERMISSION_DENIED:
            case INVALID_ARGUMENT:
                return true;
            default:
                return false;
        }
    }

    @Nullable
    private static PrecioDistintoException precioDistintoEn(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof PrecioDistintoException) return (PrecioDistintoException) t;
        }
        return null;
    }

    private static double valor(Double d) { return d != null ? d : 0; }

    /**
     * Retira el stock de un carrito, devuelve las unidades al almacén central y deja el movimiento
     * RETIRO. Igual que el envío, un reintento que encuentra el movimiento ya escrito no hace nada.
     */
    public void retirarStockDeCarrito(String sku, String carritoId, SimpleCallback callback) {
        FirebaseFirestore db = getDb();
        DocumentReference refMaestro = db.collection("inventario_maestro").document(sku);
        DocumentReference refStockCarrito = db.collection("carritos").document(carritoId)
                .collection("stock").document(sku);
        DocumentReference refMovimiento = MovimientosRepository.ref(db, carritoId,
                MovimientosRepository.nuevoId(db, carritoId));

        db.runTransaction(transaction -> {
            if (transaction.get(refMovimiento).exists()) {
                if (Config.DEBUG) Log.d("WP_STOCK", "Retiro ya aplicado: " + refMovimiento.getId());
                return null;
            }
            DocumentSnapshot snapStock = transaction.get(refStockCarrito);
            DocumentSnapshot snapMaestro = transaction.get(refMaestro);

            if (!snapStock.exists()) {
                throw new FirebaseFirestoreException("El producto ya no está en el carrito",
                        FirebaseFirestoreException.Code.NOT_FOUND);
            }

            Long cd = snapStock.getLong("cantidad_disponible");
            long cantidadEnCarrito = cd != null ? cd : 0;

            if (cantidadEnCarrito > 0) {
                // Sin producto en el maestro las unidades no tendrían a dónde volver: no se retira
                if (!snapMaestro.exists()) {
                    throw new FirebaseFirestoreException(texto(R.string.retiro_producto_sin_inventario),
                            FirebaseFirestoreException.Code.NOT_FOUND);
                }
                Long sa = snapMaestro.getLong("stock_almacen");
                long stockAlmacen = sa != null ? sa : 0;
                transaction.update(refMaestro, "stock_almacen", stockAlmacen + cantidadEnCarrito);
                transaction.set(MovimientosRepository.refMaestro(db, sku, refMovimiento.getId()),
                        MovimientosRepository.datosMaestro(sesion, MovimientoMaestro.RETIRO, cantidadEnCarrito,
                                stockAlmacen, stockAlmacen + cantidadEnCarrito, refMovimiento.getId(), carritoId));
            }

            transaction.delete(refStockCarrito);
            transaction.set(refMovimiento, MovimientosRepository.datos(sesion, MovimientoStock.RETIRO, sku,
                    snapStock.getString("nombre_producto"), cantidadEnCarrito, cantidadEnCarrito, 0, null));
            return null;
        }).addOnSuccessListener(v -> callback.onExito())
          .addOnFailureListener(e -> callback.onError(e.getMessage()));
    }

    private static String texto(int resId, Object... args) {
        WPApplication app = WPApplication.getInstance();
        return app != null ? app.getString(resId, args) : "";
    }
}
