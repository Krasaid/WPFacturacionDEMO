package com.nexbytes.wpfacturaciondemo.inventario;

import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.ListenerRegistration;
import com.nexbytes.wpfacturaciondemo.WPApplication;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class InventarioRepository {

    private FirebaseFirestore getDb() {
        if (WPApplication.getInstance() != null) {
            WPApplication.getInstance().inicializarFirebase();
        }
        return FirebaseFirestore.getInstance();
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

    public void crearProducto(String sku, String nombre, double precioBase, long stockInicial, long descuentoMax, SimpleCallback callback) {
        Map<String, Object> producto = new HashMap<>();
        producto.put("nombre", nombre);
        producto.put("precio_base", precioBase);
        producto.put("activo", true);
        producto.put("stock_almacen", stockInicial);
        producto.put("descuento_max", descuentoMax);

        getDb().collection("inventario_maestro").document(sku)
                .set(producto)
                .addOnSuccessListener(v -> callback.onExito())
                .addOnFailureListener(e -> callback.onError(e.getMessage()));
    }

    /** Edita nombre/precio/descuentoMax. NO toca stock_almacen ni precio_base_congelado ya repartido en carritos. */
    public void actualizarProducto(String sku, String nombre, double precioBase, long descuentoMax, SimpleCallback callback) {
        Map<String, Object> cambios = new HashMap<>();
        cambios.put("nombre", nombre);
        cambios.put("precio_base", precioBase);
        cambios.put("descuento_max", descuentoMax);

        getDb().collection("inventario_maestro").document(sku)
                .update(cambios)
                .addOnSuccessListener(v -> callback.onExito())
                .addOnFailureListener(e -> callback.onError(e.getMessage()));
    }

    /** Baja lógica: no borra el doc para no romper el historial de ventas ni el stock ya repartido. */
    public void eliminarProducto(String sku, SimpleCallback callback) {
        getDb().collection("inventario_maestro").document(sku)
                .update("activo", false)
                .addOnSuccessListener(v -> callback.onExito())
                .addOnFailureListener(e -> callback.onError(e.getMessage()));
    }

    /** Restock manual del almacén central (ej. llegó mercadería nueva del proveedor). */
    public void agregarStockAlmacen(String sku, long cantidadAAgregar, SimpleCallback callback) {
        getDb().collection("inventario_maestro").document(sku)
                .update("stock_almacen", FieldValue.increment(cantidadAAgregar))
                .addOnSuccessListener(v -> callback.onExito())
                .addOnFailureListener(e -> callback.onError(e.getMessage()));
    }

    /** La operación central de esta fase: mueve stock del almacén a un carrito, de forma atómica. */
    public void transferirStockACarrito(String sku, String carritoId, long cantidad, SimpleCallback callback) {
        DocumentReference refMaestro = getDb().collection("inventario_maestro").document(sku);
        DocumentReference refStockCarrito = getDb().collection("carritos").document(carritoId)
                .collection("stock").document(sku);

        getDb().runTransaction(transaction -> {
            DocumentSnapshot snapMaestro = transaction.get(refMaestro);
            DocumentSnapshot snapStockCarrito = transaction.get(refStockCarrito);

            if (!snapMaestro.exists()) {
                throw new FirebaseFirestoreException("Producto no encontrado",
                        FirebaseFirestoreException.Code.NOT_FOUND);
            }

            Long sa = snapMaestro.getLong("stock_almacen");
            long stockAlmacen = sa != null ? sa : 0;

            if (stockAlmacen < cantidad) {
                throw new FirebaseFirestoreException("Stock insuficiente en el almacén",
                        FirebaseFirestoreException.Code.ABORTED);
            }

            Double pb = snapMaestro.getDouble("precio_base");
            double precioBase = pb != null ? pb : 0;
            String nombreProducto = snapMaestro.getString("nombre");

            Long dm = snapMaestro.getLong("descuento_max");
            long descuentoMax = dm != null ? dm : 0;

            Long cd = snapStockCarrito.getLong("cantidad_disponible");
            long cantidadActualCarrito = snapStockCarrito.exists() && cd != null ? cd : 0;

            // Descuento atómico del almacén central
            transaction.update(refMaestro, "stock_almacen", stockAlmacen - cantidad);

            // Suma (o crea) el stock del carrito, con el precio congelado al momento de la transferencia
            Map<String, Object> nuevoStock = new HashMap<>();
            nuevoStock.put("nombre_producto", nombreProducto);
            nuevoStock.put("precio_base_congelado", precioBase);
            nuevoStock.put("cantidad_disponible", cantidadActualCarrito + cantidad);
            nuevoStock.put("descuento_max", descuentoMax);
            transaction.set(refStockCarrito, nuevoStock);

            return null;
        }).addOnSuccessListener(v -> callback.onExito())
          .addOnFailureListener(e -> callback.onError(e.getMessage()));
    }

    /** Retira el stock de un carrito y devuelve las unidades al almacén central. */
    public void retirarStockDeCarrito(String sku, String carritoId, SimpleCallback callback) {
        DocumentReference refMaestro = getDb().collection("inventario_maestro").document(sku);
        DocumentReference refStockCarrito = getDb().collection("carritos").document(carritoId)
                .collection("stock").document(sku);

        getDb().runTransaction(transaction -> {
            DocumentSnapshot snapStock = transaction.get(refStockCarrito);
            DocumentSnapshot snapMaestro = transaction.get(refMaestro);

            if (!snapStock.exists()) {
                throw new FirebaseFirestoreException("El producto ya no está en el carrito",
                        FirebaseFirestoreException.Code.NOT_FOUND);
            }

            Long cd = snapStock.getLong("cantidad_disponible");
            long cantidadEnCarrito = cd != null ? cd : 0;

            if (snapMaestro.exists() && cantidadEnCarrito > 0) {
                Long sa = snapMaestro.getLong("stock_almacen");
                long stockAlmacen = sa != null ? sa : 0;
                transaction.update(refMaestro, "stock_almacen", stockAlmacen + cantidadEnCarrito);
            }

            transaction.delete(refStockCarrito);
            return null;
        }).addOnSuccessListener(v -> callback.onExito())
          .addOnFailureListener(e -> callback.onError(e.getMessage()));
    }
}