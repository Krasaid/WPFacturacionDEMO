package com.nexbytes.wpfacturaciondemo.corte;

import androidx.annotation.Nullable;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class ProductosVendidosRepository {

    public interface ReporteCallback {
        void onExito(List<ProductoVendido> productos, int totalItems);
        void onError(Exception e);
    }

    private static final int LIMITE_ITEMS = 3000;

    /** Rango [desde, hasta) en formato yyyy-MM-dd. */
    public void obtenerReporte(String fechaDesde, String fechaHasta,
                                @Nullable String carritoId,
                                ReporteCallback callback) {

        FirebaseFirestore db = FirebaseFirestore.getInstance();

        Query consultaItems = db.collectionGroup("items")
                .whereGreaterThanOrEqualTo("fecha", fechaDesde)
                .whereLessThan("fecha", fechaHasta)
                .limit(LIMITE_ITEMS);
        if (carritoId != null) consultaItems = consultaItems.whereEqualTo("carrito_id", carritoId);

        // Los items no llevan el campo anulada (y las reglas no dejan modificarlos):
        // se descartan por el ticket anulado, consultando las ventas anuladas del mismo rango.
        Query consultaAnuladas = db.collection("ventas")
                .whereEqualTo("anulada", true)
                .whereGreaterThanOrEqualTo("fecha", fechaDesde)
                .whereLessThan("fecha", fechaHasta);
        if (carritoId != null) consultaAnuladas = consultaAnuladas.whereEqualTo("carrito_id", carritoId);

        Task<QuerySnapshot> tareaItems = consultaItems.get();
        Task<QuerySnapshot> tareaAnuladas = consultaAnuladas.get();

        Tasks.whenAllSuccess(tareaItems, tareaAnuladas)
                .addOnSuccessListener(ignorado -> {
                    QuerySnapshot snapshot = tareaItems.getResult();

                    Set<String> ticketsAnulados = new HashSet<>();
                    for (DocumentSnapshot venta : tareaAnuladas.getResult().getDocuments()) {
                        ticketsAnulados.add(venta.getId());
                    }

                    List<AgregadorReportes.ItemFila> filas = new ArrayList<>();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        filas.add(new AgregadorReportes.ItemFila(
                                ticketDe(doc),
                                doc.getString("producto_id"),
                                doc.getString("nombre_producto"),
                                intDe(doc.get("cantidad")),
                                num(doc.get("subtotal")),
                                num(doc.get("ganancia_empresa")),
                                num(doc.get("ganancia_vendedor"))));
                    }

                    // snapshot.size() es lo leído de items (sirve para el aviso de límite), no lo mostrado.
                    callback.onExito(AgregadorReportes.productosVendidos(filas, ticketsAnulados), snapshot.size());
                })
                .addOnFailureListener(callback::onError);
    }

    /** ticket_id del item; si falta, el id del ticket padre (ventas/{id}/items/{item}). */
    @Nullable
    private String ticketDe(DocumentSnapshot item) {
        String ticketId = item.getString("ticket_id");
        if (ticketId != null) return ticketId;
        DocumentReference ticket = item.getReference().getParent().getParent();
        return ticket != null ? ticket.getId() : null;
    }

    private double num(Object o) { return o != null ? ((Number) o).doubleValue() : 0; }
    private int intDe(Object o) { return o != null ? ((Number) o).intValue() : 0; }
}