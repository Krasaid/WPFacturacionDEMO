package com.nexbytes.wpfacturaciondemo.corte;

import androidx.annotation.Nullable;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.AggregateField;
import com.google.firebase.firestore.AggregateSource;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.nexbytes.wpfacturaciondemo.WPApplication;
import com.nexbytes.wpfacturaciondemo.util.FechaUtils;

import java.util.ArrayList;
import java.util.List;

public class CorteDiarioRepository {

    private FirebaseFirestore getDb() {
        if (WPApplication.getInstance() != null) {
            WPApplication.getInstance().inicializarFirebase();
        }
        return FirebaseFirestore.getInstance();
    }

    public interface ResumenCallback {
        void onExito(ResumenDiario resumen);
        void onError(Exception e);
    }

    public interface TopCallback {
        void onExito(List<VentaResumen> top);
        void onError(Exception e);
    }

    /** Resumen agregado del día. carritoId nulo = todos los carritos (vista Admin global). */
    public void obtenerResumenDelDia(@Nullable String carritoId, ResumenCallback callback) {
        Query query = construirQueryDelDia(carritoId);

        query.aggregate(
                AggregateField.sum("total_ticket"),
                AggregateField.sum("ganancia_empresa_total"),
                AggregateField.sum("ganancia_vendedor_total"),
                AggregateField.count()
        ).get(AggregateSource.SERVER).addOnSuccessListener(snap -> {
            ResumenDiario resumen = new ResumenDiario();
            resumen.setTotalVendido(valorODouble(snap.get(AggregateField.sum("total_ticket"))));
            resumen.setGananciaEmpresa(valorODouble(snap.get(AggregateField.sum("ganancia_empresa_total"))));
            resumen.setGananciaVendedor(valorODouble(snap.get(AggregateField.sum("ganancia_vendedor_total"))));
            resumen.setCantidadVentas((int) snap.getCount());
            callback.onExito(resumen);
        }).addOnFailureListener(callback::onError);
    }

    /** Top N ventas del día por ganancia_vendedor. */
    public void obtenerTopGananciaExtra(@Nullable String vendedorId, @Nullable String carritoId,
                                        int limite, TopCallback callback) {
        Query query = getDb().collectionGroup("items")
                .whereEqualTo("fecha", FechaUtils.fechaHoyISO());

        if (vendedorId != null) {
            query = query.whereEqualTo("vendedor_id", vendedorId);
        }
        if (carritoId != null) {
            query = query.whereEqualTo("carrito_id", carritoId);
        }

        query.orderBy("ganancia_vendedor", Query.Direction.DESCENDING)
                .limit(limite)
                .get()
                .addOnSuccessListener(snapshot -> {
                    List<VentaResumen> lista = new ArrayList<>();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        VentaResumen r = new VentaResumen();
                        r.setNombreProducto(doc.getString("nombre_producto"));
                        r.setVendedorNombre(doc.getString("vendedor_nombre"));
                        Double g = doc.getDouble("ganancia_vendedor");
                        r.setGananciaVendedor(g != null ? g : 0);
                        lista.add(r);
                    }
                    callback.onExito(lista);
                }).addOnFailureListener(callback::onError);
    }

    private Query construirQueryDelDia(@Nullable String carritoId) {
        Timestamp[] rango = FechaUtils.rangoDeHoy();

        Query query = getDb().collection("ventas")
                .whereGreaterThanOrEqualTo("timestamp", rango[0])
                .whereLessThan("timestamp", rango[1]);

        if (carritoId != null) {
            query = query.whereEqualTo("carrito_id", carritoId);
        }
        return query;
    }

    private double valorODouble(Object valor) {
        return valor != null ? ((Number) valor).doubleValue() : 0;
    }
}