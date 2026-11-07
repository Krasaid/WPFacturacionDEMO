package com.nexbytes.wpfacturaciondemo.inventario;

import android.util.Log;

import androidx.annotation.Nullable;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.Source;
import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.SessionManager;
import com.nexbytes.wpfacturaciondemo.WPApplication;
import com.nexbytes.wpfacturaciondemo.util.Config;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Fusiona un producto duplicado de inventario_maestro con el que se queda. Nunca borra el
 * producto ni renombra ids: el duplicado queda inactivo con fusionado_en = id del que se queda.
 */
public class FusionRepository {

    private final FirebaseFirestore firestore;
    private final SessionManager sesion;

    public FusionRepository() {
        this(firestorePorDefecto(), SessionManager.getInstance());
    }

    /** Permite indicar otra instancia de Firestore y otra sesión; la app usa el constructor sin argumentos. */
    public FusionRepository(FirebaseFirestore firestore, SessionManager sesion) {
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

    public interface PlanCallback {
        void onExito(PlanFusion plan);
        void onError(String mensaje);
    }

    public interface FusionCallback {
        /** @param despublicar el duplicado estaba en el catálogo web: falta despublicarlo */
        void onExito(boolean despublicar);
        /** Algo cambió desde que se armó el plan (precios, carritos): revisar y confirmar de nuevo. */
        void onPlanCambio();
        void onError(String mensaje);
    }

    /** Cortan la transacción sin escribir; al no ser de Firestore, el SDK no las reintenta. */
    private static final class PlanCambioException extends RuntimeException {
        PlanCambioException() { super("El plan de fusión cambió"); }
    }

    /** Lee del servidor el estado actual de los dos productos y de cada carrito. */
    public void prepararPlan(String seQuedaId, String duplicadoId, PlanCallback callback) {
        if (seQuedaId.equals(duplicadoId)) {
            callback.onError(texto(R.string.fusion_mismo_producto));
            return;
        }
        FirebaseFirestore db = getDb();
        Task<DocumentSnapshot> tSeQueda = refMaestro(db, seQuedaId).get(Source.SERVER);
        Task<DocumentSnapshot> tDuplicado = refMaestro(db, duplicadoId).get(Source.SERVER);
        Task<DocumentSnapshot> tCatalogo = db.collection("catalogo_publico").document(duplicadoId).get(Source.SERVER);
        Task<QuerySnapshot> tCarritos = db.collection("carritos").get(Source.SERVER);

        Tasks.whenAllSuccess(tSeQueda, tDuplicado, tCarritos).addOnSuccessListener(ignorado -> {
            DocumentSnapshot docSeQueda = tSeQueda.getResult();
            DocumentSnapshot docDuplicado = tDuplicado.getResult();
            String error = validar(docSeQueda, docDuplicado, seQuedaId, duplicadoId);
            if (error != null) {
                callback.onError(error);
                return;
            }

            List<DocumentSnapshot> carritos = tCarritos.getResult().getDocuments();
            List<Task<DocumentSnapshot>> tStock = new ArrayList<>();
            for (DocumentSnapshot carrito : carritos) {
                tStock.add(refStock(db, carrito.getId(), seQuedaId).get(Source.SERVER));
                tStock.add(refStock(db, carrito.getId(), duplicadoId).get(Source.SERVER));
            }

            Tasks.whenAllComplete(tCatalogo).continueWithTask(t -> Tasks.whenAllSuccess(tStock))
                    .addOnSuccessListener(ignorado2 -> {
                        List<PlanFusion.Carrito> planCarritos = new ArrayList<>();
                        for (int i = 0; i < carritos.size(); i++) {
                            planCarritos.add(carritoDesde(carritos.get(i),
                                    tStock.get(2 * i).getResult(), tStock.get(2 * i + 1).getResult()));
                        }
                        // Si no se pudo leer el catálogo, se intenta despublicar igual (no hace daño)
                        boolean enCatalogo = !tCatalogo.isSuccessful()
                                || (tCatalogo.getResult().exists()
                                    && Boolean.TRUE.equals(tCatalogo.getResult().getBoolean("activo")));
                        callback.onExito(new PlanFusion(ProductoInventario.desde(docSeQueda),
                                ProductoInventario.desde(docDuplicado), enCatalogo, planCarritos));
                    })
                    .addOnFailureListener(e -> callback.onError(e.getMessage()));
        }).addOnFailureListener(e -> callback.onError(e.getMessage()));
    }

    /**
     * Una sola transacción: bodega, duplicado inactivo, stock de cada carrito y un movimiento FUSION
     * por carrito afectado. El id de operación se genera antes: si un reintento del SDK encuentra
     * fusion_id ya escrito en el duplicado, la fusión ya se aplicó y no se repite.
     */
    public void fusionar(PlanFusion plan, Map<String, ReglasFusion.Eleccion> elecciones, FusionCallback callback) {
        FirebaseFirestore db = getDb();
        String seQuedaId = plan.getSeQueda().getSku();
        String duplicadoId = plan.getDuplicado().getSku();
        String operacionId = db.collection("inventario_maestro").document().getId();
        DocumentReference refSeQueda = refMaestro(db, seQuedaId);
        DocumentReference refDuplicado = refMaestro(db, duplicadoId);

        db.runTransaction(transaction -> {
            // 1) Leer todo antes de escribir
            DocumentSnapshot docDuplicado = transaction.get(refDuplicado);
            if (operacionId.equals(docDuplicado.getString("fusion_id"))) {
                if (Config.DEBUG) Log.d("WP_FUSION", "Fusión ya aplicada: " + operacionId);
                return null;
            }
            DocumentSnapshot docSeQueda = transaction.get(refSeQueda);
            String error = validar(docSeQueda, docDuplicado, seQuedaId, duplicadoId);
            if (error != null) {
                throw new FirebaseFirestoreException(error, FirebaseFirestoreException.Code.INVALID_ARGUMENT);
            }

            Map<String, DocumentSnapshot> stockSeQueda = new HashMap<>();
            Map<String, DocumentSnapshot> stockDuplicado = new HashMap<>();
            for (PlanFusion.Carrito c : plan.getCarritos()) {
                stockSeQueda.put(c.getCarritoId(), transaction.get(refStock(db, c.getCarritoId(), seQuedaId)));
                stockDuplicado.put(c.getCarritoId(), transaction.get(refStock(db, c.getCarritoId(), duplicadoId)));
            }

            ProductoInventario seQueda = ProductoInventario.desde(docSeQueda);
            ProductoInventario duplicado = ProductoInventario.desde(docDuplicado);

            // 2) Decidir cada carrito con los datos actuales; si algo no coincide con lo confirmado, cortar
            List<PlanFusion.Carrito> actuales = new ArrayList<>();
            Map<String, ReglasFusion.ResultadoCarrito> resultados = new HashMap<>();
            for (PlanFusion.Carrito c : plan.getCarritos()) {
                PlanFusion.Carrito actual = carritoDesde(c.getCarritoId(), c.getNombre(),
                        stockSeQueda.get(c.getCarritoId()), stockDuplicado.get(c.getCarritoId()));
                if (!actual.isExisteDuplicado()) continue;
                if (!c.isExisteDuplicado() || c.getCantDuplicado() != actual.getCantDuplicado()) {
                    throw new PlanCambioException();
                }
                ReglasFusion.ResultadoCarrito r = ReglasFusion.resolverCarrito(
                        actual.isExisteSeQueda(), actual.getCantSeQueda(), actual.getBaseSeQueda(),
                        valor(stockSeQueda.get(c.getCarritoId()).getDouble("precio_compra_congelado")),
                        actual.getCantDuplicado(), actual.getBaseDuplicado(),
                        valor(stockDuplicado.get(c.getCarritoId()).getDouble("precio_compra_congelado")),
                        seQueda.getPrecioBase(), seQueda.getPrecioCompra(),
                        elecciones.get(c.getCarritoId()));
                if (r.requiereEleccion()) throw new PlanCambioException();
                actuales.add(actual);
                resultados.put(c.getCarritoId(), r);
            }
            if (duplicado.getStockAlmacen() != plan.getDuplicado().getStockAlmacen()) {
                throw new PlanCambioException();
            }

            // 3) Escribir: bodega
            long bodegaSeQueda = seQueda.getStockAlmacen();
            long bodegaDuplicado = duplicado.getStockAlmacen();
            transaction.update(refSeQueda, "stock_almacen", bodegaSeQueda + bodegaDuplicado);
            if (bodegaDuplicado != 0) {
                transaction.set(MovimientosRepository.refMaestro(db, seQuedaId, operacionId),
                        MovimientosRepository.datosMaestro(sesion, MovimientoMaestro.FUSION_ENTRADA, bodegaDuplicado,
                                bodegaSeQueda, bodegaSeQueda + bodegaDuplicado, operacionId, null));
                transaction.set(MovimientosRepository.refMaestro(db, duplicadoId, operacionId),
                        MovimientosRepository.datosMaestro(sesion, MovimientoMaestro.FUSION_SALIDA, bodegaDuplicado,
                                bodegaDuplicado, 0, operacionId, null));
            }
            Map<String, Object> cambiosDuplicado = new HashMap<>();
            cambiosDuplicado.put("stock_almacen", 0);
            cambiosDuplicado.put("activo", false);
            cambiosDuplicado.put("fusionado_en", seQuedaId);
            cambiosDuplicado.put("fusionado_el", FieldValue.serverTimestamp());
            cambiosDuplicado.put("fusion_id", operacionId);
            transaction.update(refDuplicado, cambiosDuplicado);

            // 4) Carritos: sumar al que se queda, borrar el stock del duplicado, dejar el movimiento
            for (PlanFusion.Carrito c : actuales) {
                ReglasFusion.ResultadoCarrito r = resultados.get(c.getCarritoId());
                DocumentReference refSeQuedaCarrito = refStock(db, c.getCarritoId(), seQuedaId);

                if (r.isCreaDocumento()) {
                    Map<String, Object> nuevo = new HashMap<>();
                    nuevo.put("nombre_producto", seQueda.getNombre());
                    nuevo.put("precio_base_congelado", r.getPrecioBase());
                    nuevo.put("precio_compra_congelado", r.getPrecioCompra());
                    nuevo.put("cantidad_disponible", r.getDespues());
                    nuevo.put("descuento_max", seQueda.getDescuentoMax());
                    transaction.set(refSeQuedaCarrito, nuevo);
                } else {
                    Map<String, Object> cambios = new HashMap<>();
                    cambios.put("cantidad_disponible", r.getDespues());
                    cambios.put("precio_base_congelado", r.getPrecioBase());
                    cambios.put("precio_compra_congelado", r.getPrecioCompra());
                    transaction.update(refSeQuedaCarrito, cambios);
                }
                transaction.delete(refStock(db, c.getCarritoId(), duplicadoId));

                Map<String, Object> movimiento = MovimientosRepository.datos(sesion, MovimientoStock.FUSION, seQuedaId,
                        seQueda.getNombre(), c.getCantDuplicado(), r.getAntes(), r.getDespues(), operacionId);
                movimiento.put("producto_origen", duplicadoId);
                movimiento.put("nombre_origen", duplicado.getNombre());
                double precioAnterior = c.isExisteSeQueda() ? c.getBaseSeQueda() : c.getBaseDuplicado();
                boolean precioCambiado = !PreciosEnvio.mismoPrecio(precioAnterior, r.getPrecioBase());
                movimiento.put("precio_cambiado", precioCambiado);
                if (precioCambiado) {
                    movimiento.put("precio_anterior", precioAnterior);
                    movimiento.put("precio_nuevo", r.getPrecioBase());
                }
                transaction.set(MovimientosRepository.ref(db, c.getCarritoId(),
                        MovimientoStock.idFusion(operacionId, c.getCarritoId())), movimiento);
            }
            return null;
        }).addOnSuccessListener(v -> callback.onExito(plan.isDuplicadoEnCatalogo()))
          .addOnFailureListener(e -> {
              if (Config.DEBUG) Log.e("WP_FUSION", "Fallo la fusión " + operacionId, e);
              if (e instanceof PlanCambioException || e.getCause() instanceof PlanCambioException) {
                  callback.onPlanCambio();
              } else {
                  callback.onError(e.getMessage());
              }
          });
    }

    /** Mensaje de error si los productos no se pueden fusionar; null si se puede. */
    @Nullable
    private static String validar(DocumentSnapshot seQueda, DocumentSnapshot duplicado,
                                  String seQuedaId, String duplicadoId) {
        if (!seQueda.exists()) return texto(R.string.fusion_no_encontrado, seQuedaId);
        if (!duplicado.exists()) return texto(R.string.fusion_no_encontrado, duplicadoId);
        if (!Boolean.TRUE.equals(seQueda.getBoolean("activo"))) {
            return texto(R.string.fusion_producto_inactivo, nombreDe(seQueda));
        }
        if (!Boolean.TRUE.equals(duplicado.getBoolean("activo"))) {
            return texto(R.string.fusion_producto_inactivo, nombreDe(duplicado));
        }
        return null;
    }

    private static PlanFusion.Carrito carritoDesde(DocumentSnapshot carrito, DocumentSnapshot seQueda,
                                                   DocumentSnapshot duplicado) {
        String nombre = carrito.getString("nombre") != null ? carrito.getString("nombre") : carrito.getId();
        return carritoDesde(carrito.getId(), nombre, seQueda, duplicado);
    }

    private static PlanFusion.Carrito carritoDesde(String carritoId, String nombre,
                                                   DocumentSnapshot seQueda, DocumentSnapshot duplicado) {
        return new PlanFusion.Carrito(carritoId, nombre,
                seQueda.exists(), largo(seQueda.getLong("cantidad_disponible")),
                valor(seQueda.getDouble("precio_base_congelado")), valor(seQueda.getDouble("precio_compra_congelado")),
                duplicado.exists(), largo(duplicado.getLong("cantidad_disponible")),
                valor(duplicado.getDouble("precio_base_congelado")), valor(duplicado.getDouble("precio_compra_congelado")));
    }

    private static DocumentReference refMaestro(FirebaseFirestore db, String id) {
        return db.collection("inventario_maestro").document(id);
    }

    private static DocumentReference refStock(FirebaseFirestore db, String carritoId, String sku) {
        return db.collection("carritos").document(carritoId).collection("stock").document(sku);
    }

    private static String nombreDe(DocumentSnapshot doc) {
        return doc.getString("nombre") != null ? doc.getString("nombre") : doc.getId();
    }

    private static double valor(Double d) { return d != null ? d : 0; }
    private static long largo(Long l) { return l != null ? l : 0; }

    private static String texto(int resId, Object... args) {
        WPApplication app = WPApplication.getInstance();
        return app != null ? app.getString(resId, args) : "";
    }
}
