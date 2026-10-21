package com.nexbytes.wpfacturaciondemo.corte;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.nexbytes.wpfacturaciondemo.vendedor.Venta;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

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
                    List<AgregadorReportes.VentaFila> filas = new ArrayList<>();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        Venta v = Venta.desde(doc);
                        filas.add(new AgregadorReportes.VentaFila(v.getVendedorId(), v.getVendedorNombre(),
                                v.isAnulada(), v.getTotalTicket(),
                                v.getGananciaEmpresaTotal(), v.getGananciaVendedorTotal()));
                    }

                    AgregadorReportes.PorVendedor resultado = AgregadorReportes.porVendedor(filas);
                    callback.onExito(resultado.getVendedores(), resultado.getTotalGeneral());
                })
                .addOnFailureListener(callback::onError);
    }
}