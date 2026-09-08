package com.nexbytes.wpfacturaciondemo.admin;

import androidx.annotation.Nullable;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ProductosVendidosRepository {

    public interface ReporteCallback {
        void onExito(List<ProductoVendido> productos, int totalItems);
        void onError(Exception e);
    }

    private static final int LIMITE_ITEMS = 3000;

    /**
     * Rango por el campo 'fecha' (texto yyyy-MM-dd). Funciona porque ese formato
     * ordena alfabéticamente igual que cronológicamente.
     * fechaHasta es EXCLUSIVA.
     */
    public void obtenerReporte(String fechaDesde, String fechaHasta,
                                @Nullable String carritoId,
                                ReporteCallback callback) {

        Query query = FirebaseFirestore.getInstance()
                .collectionGroup("items")
                .whereGreaterThanOrEqualTo("fecha", fechaDesde)
                .whereLessThan("fecha", fechaHasta)
                .limit(LIMITE_ITEMS);

        if (carritoId != null) query = query.whereEqualTo("carrito_id", carritoId);

        query.get()
            .addOnSuccessListener(snapshot -> {
                Map<String, ProductoVendido> mapa = new HashMap<>();

                for (DocumentSnapshot doc : snapshot.getDocuments()) {
                    String sku = doc.getString("producto_id");
                    if (sku == null) continue;

                    ProductoVendido pv = mapa.get(sku);
                    if (pv == null) {
                        pv = new ProductoVendido(sku, doc.getString("nombre_producto"));
                        mapa.put(sku, pv);
                    }

                    pv.acumular(
                            intDe(doc.get("cantidad")),
                            num(doc.get("subtotal")),
                            num(doc.get("ganancia_empresa")),
                            num(doc.get("ganancia_vendedor")));
                }

                callback.onExito(new ArrayList<>(mapa.values()), snapshot.size());
            })
            .addOnFailureListener(callback::onError);
    }

    private double num(Object o) { return o != null ? ((Number) o).doubleValue() : 0; }
    private int intDe(Object o) { return o != null ? ((Number) o).intValue() : 0; }
}
