package com.nexbytes.wpfacturaciondemo.admin;

import androidx.annotation.Nullable;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.AggregateField;
import com.google.firebase.firestore.AggregateSource;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.nexbytes.wpfacturaciondemo.corte.ResumenDiario;
import com.nexbytes.wpfacturaciondemo.vendedor.Venta;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

public class HistorialRepository {

    public interface FacturasCallback {
        void onExito(List<Venta> facturas);
        void onError(Exception e);
    }

    public interface TotalesCallback {
        void onExito(ResumenDiario resumen);
        void onError(Exception e);
    }

    private Query construirQuery(Date desde, Date hasta, @Nullable String carritoId) {
        Query query = FirebaseFirestore.getInstance().collection("ventas")
                .whereGreaterThanOrEqualTo("timestamp", new Timestamp(desde))
                .whereLessThan("timestamp", new Timestamp(hasta));

        if (carritoId != null) query = query.whereEqualTo("carrito_id", carritoId);
        return query;
    }

    /** Listado detallado — para día y mes. */
    public void obtenerFacturas(Date desde, Date hasta, @Nullable String carritoId,
                                 FacturasCallback callback) {
        construirQuery(desde, hasta, carritoId)
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .limit(500)
            .get()
            .addOnSuccessListener(snapshot -> {
                List<Venta> lista = new ArrayList<>();
                for (DocumentSnapshot doc : snapshot.getDocuments()) {
                    lista.add(Venta.desde(doc));
                }
                callback.onExito(lista);
            })
            .addOnFailureListener(callback::onError);
    }

    /** Solo totales — para año, sin traer documentos. */
    public void obtenerTotales(Date desde, Date hasta, @Nullable String carritoId,
                                TotalesCallback callback) {
        construirQuery(desde, hasta, carritoId)
            .aggregate(
                AggregateField.sum("total_ticket"),
                AggregateField.sum("ganancia_empresa_total"),
                AggregateField.sum("ganancia_vendedor_total"),
                AggregateField.count())
            .get(AggregateSource.SERVER)
            .addOnSuccessListener(snap -> {
                ResumenDiario r = new ResumenDiario();
                r.setTotalVendido(num(snap.get(AggregateField.sum("total_ticket"))));
                r.setGananciaEmpresa(num(snap.get(AggregateField.sum("ganancia_empresa_total"))));
                r.setGananciaVendedor(num(snap.get(AggregateField.sum("ganancia_vendedor_total"))));
                r.setCantidadVentas((int) snap.getCount());
                callback.onExito(r);
            })
            .addOnFailureListener(callback::onError);
    }

    private double num(Object o) { return o != null ? ((Number) o).doubleValue() : 0; }
}
