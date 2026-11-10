package com.nexbytes.wpfacturaciondemo.inventario;

import androidx.annotation.Nullable;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.nexbytes.wpfacturaciondemo.BuildConfig;
import com.nexbytes.wpfacturaciondemo.SessionManager;
import com.nexbytes.wpfacturaciondemo.WPApplication;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Historial de movimientos de stock por carrito. Solo el admin puede leerlo (reglas). */
public class MovimientosRepository {

    private static final int LIMITE = 200;

    private FirebaseFirestore getDb() {
        if (WPApplication.getInstance() != null) {
            WPApplication.getInstance().inicializarFirebase();
        }
        return FirebaseFirestore.getInstance();
    }

    public interface MovimientosCallback {
        void onExito(List<MovimientoStock> movimientos);
        void onError(Exception e);
    }

    public static DocumentReference ref(FirebaseFirestore db, String carritoId, String movimientoId) {
        return db.collection("carritos").document(carritoId)
                .collection("movimientos").document(movimientoId);
    }

    /** Id nuevo, generado antes de la transacción para que un reintento no duplique el movimiento. */
    public static String nuevoId(FirebaseFirestore db, String carritoId) {
        return db.collection("carritos").document(carritoId).collection("movimientos").document().getId();
    }

    /**
     * Datos del movimiento con quién lo hizo (sesión actual) y la hora del servidor.
     * Las reglas exigen uid == request.auth.uid y timestamp == request.time.
     */
    public static Map<String, Object> datos(String tipo, String productoId, String nombreProducto,
                                            long cantidad, long antes, long despues, @Nullable String ref) {
        return datos(SessionManager.getInstance(), tipo, productoId, nombreProducto, cantidad, antes, despues, ref);
    }

    /** Igual que el anterior, con la sesión indicada por quien llama. */
    public static Map<String, Object> datos(SessionManager session, String tipo, String productoId, String nombreProducto,
                                            long cantidad, long antes, long despues, @Nullable String ref) {
        Map<String, Object> mov = new HashMap<>();
        mov.put("tipo", tipo);
        mov.put("producto_id", productoId);
        mov.put("nombre_producto", nombreProducto);
        mov.put("cantidad", cantidad);
        mov.put("antes", antes);
        mov.put("despues", despues);
        mov.put("uid", session.getUid());
        mov.put("nombre", session.getNombre());
        mov.put("ref", ref);
        mov.put("timestamp", FieldValue.serverTimestamp());
        mov.put("app_version", (long) BuildConfig.VERSION_CODE);
        mov.put("app_version_name", BuildConfig.VERSION_NAME);
        return mov;
    }

    public static DocumentReference refMaestro(FirebaseFirestore db, String productoId, String movimientoId) {
        return db.collection("inventario_maestro").document(productoId)
                .collection("movimientos").document(movimientoId);
    }

    /**
     * Datos de un cambio de stock_almacen. Las reglas exigen uid == request.auth.uid y
     * timestamp == request.time.
     *
     * @param ref       id de la operación relacionada: movimiento del carrito, venta, fusión o reactivación
     * @param carritoId carrito de la operación, para localizar ref; null si no hay carrito
     */
    public static Map<String, Object> datosMaestro(SessionManager session, String tipo, long cantidad,
                                                   long antes, long despues, @Nullable String ref,
                                                   @Nullable String carritoId) {
        Map<String, Object> mov = new HashMap<>();
        mov.put("tipo", tipo);
        mov.put("cantidad", cantidad);
        mov.put("antes", antes);
        mov.put("despues", despues);
        mov.put("uid", session.getUid());
        mov.put("ref", ref);
        mov.put("timestamp", FieldValue.serverTimestamp());
        mov.put("app_version", (long) BuildConfig.VERSION_CODE);
        mov.put("app_version_name", BuildConfig.VERSION_NAME);
        if (carritoId != null) mov.put("carrito_id", carritoId);
        return mov;
    }

    /** Movimientos de un producto en un carrito, del más reciente al más antiguo. */
    public void consultarPorProducto(String carritoId, String productoId, MovimientosCallback callback) {
        getDb().collection("carritos").document(carritoId).collection("movimientos")
                .whereEqualTo("producto_id", productoId)
                .orderBy("timestamp", Query.Direction.DESCENDING)
                .limit(LIMITE)
                .get()
                .addOnSuccessListener(snapshot -> {
                    List<MovimientoStock> lista = new ArrayList<>();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        lista.add(desde(doc));
                    }
                    callback.onExito(lista);
                })
                .addOnFailureListener(callback::onError);
    }

    /** Todos los movimientos del carrito (cualquier producto, también los ya retirados), del más reciente al más antiguo. */
    public void consultarPorCarrito(String carritoId, MovimientosCallback callback) {
        getDb().collection("carritos").document(carritoId).collection("movimientos")
                .orderBy("timestamp", Query.Direction.DESCENDING)
                .limit(LIMITE)
                .get()
                .addOnSuccessListener(snapshot -> {
                    List<MovimientoStock> lista = new ArrayList<>();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        lista.add(desde(doc));
                    }
                    callback.onExito(lista);
                })
                .addOnFailureListener(callback::onError);
    }

    private static MovimientoStock desde(DocumentSnapshot doc) {
        Timestamp ts = doc.getTimestamp("timestamp");
        return new MovimientoStock(
                doc.getString("tipo"),
                doc.getString("producto_id"),
                doc.getString("nombre_producto"),
                largo(doc.getLong("cantidad")),
                largo(doc.getLong("antes")),
                largo(doc.getLong("despues")),
                doc.getString("uid"),
                doc.getString("nombre"),
                doc.getString("ref"),
                ts != null ? ts.toDate() : null,
                Boolean.TRUE.equals(doc.getBoolean("al_almacen")),
                Boolean.TRUE.equals(doc.getBoolean("precio_cambiado")),
                decimal(doc.getDouble("precio_anterior")),
                decimal(doc.getDouble("precio_nuevo")),
                doc.contains("descuento_nuevo"),
                largo(doc.getLong("descuento_anterior")),
                largo(doc.getLong("descuento_nuevo")),
                doc.getString("producto_origen"),
                doc.getString("nombre_origen"));
    }

    private static long largo(Long valor) { return valor != null ? valor : 0; }
    private static double decimal(Double valor) { return valor != null ? valor : 0; }
}
