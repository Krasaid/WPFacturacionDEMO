package com.nexbytes.wpfacturaciondemo.corte;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.nexbytes.wpfacturaciondemo.vendedor.Venta;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class HistorialVendedorRepository {

    public interface ResumenCallback {
        void onExito(List<ResumenVendedor> vendedores, double totalGeneral);
        void onError(Exception e);
    }

    public void obtenerPorVendedor(Date desde, Date hasta, ResumenCallback callback) {
        FirebaseFirestore.getInstance().collection("ventas")
                .whereGreaterThanOrEqualTo("timestamp", new Timestamp(desde))
                .whereLessThan("timestamp", new Timestamp(hasta))
                .limit(2000)
                .get()
                .addOnSuccessListener(snapshot -> {
                    Map<String, ResumenVendedor> mapa = new HashMap<>();
                    double totalGeneral = 0;

                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        Venta v = Venta.desde(doc);
                        String uid = v.getVendedorId();
                        if (uid == null) continue;

                        ResumenVendedor rv = mapa.get(uid);
                        if (rv == null) {
                            rv = new ResumenVendedor(uid, v.getVendedorNombre());
                            mapa.put(uid, rv);
                        }
                        rv.acumular(v);
                        totalGeneral += v.getTotalTicket();
                    }

                    List<ResumenVendedor> lista = new ArrayList<>(mapa.values());
                    // Mayor venta primero
                    lista.sort((a, b) -> Double.compare(b.getTotalVendido(), a.getTotalVendido()));

                    callback.onExito(lista, totalGeneral);
                })
                .addOnFailureListener(callback::onError);
    }
}