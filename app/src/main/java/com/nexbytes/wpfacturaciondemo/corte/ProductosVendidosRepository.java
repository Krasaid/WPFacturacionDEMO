package com.nexbytes.wpfacturaciondemo.corte;

import androidx.annotation.Nullable;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldPath;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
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

        // Productos dados de baja: los fusionados suman sus ventas al que se quedó
        Task<QuerySnapshot> tareaItems = consultaItems.get();
        Task<QuerySnapshot> tareaAnuladas = consultaAnuladas.get();
        Task<QuerySnapshot> tareaInactivos = db.collection("inventario_maestro")
                .whereEqualTo("activo", false).get();

        Tasks.whenAllComplete(tareaItems, tareaAnuladas, tareaInactivos)
                .addOnSuccessListener(ignorado -> {
                    if (!tareaItems.isSuccessful()) {
                        callback.onError(tareaItems.getException());
                        return;
                    }
                    if (!tareaAnuladas.isSuccessful()) {
                        callback.onError(tareaAnuladas.getException());
                        return;
                    }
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

                    // Si no se pudieron leer los fusionados, el reporte sale igual, sin unificarlos
                    Map<String, String> fusionadoEn = new HashMap<>();
                    if (tareaInactivos.isSuccessful()) {
                        for (DocumentSnapshot p : tareaInactivos.getResult().getDocuments()) {
                            String destino = p.getString("fusionado_en");
                            if (destino != null) fusionadoEn.put(p.getId(), destino);
                        }
                    }

                    // snapshot.size() es lo leído de items (sirve para el aviso de límite), no lo mostrado.
                    int leidos = snapshot.size();
                    Set<String> destinos = AgregadorReportes.destinosDeFusion(filas, fusionadoEn);
                    if (destinos.isEmpty()) {
                        callback.onExito(AgregadorReportes.productosVendidos(filas, ticketsAnulados,
                                fusionadoEn, new HashMap<>()), leidos);
                        return;
                    }
                    leerNombres(db, new ArrayList<>(destinos), nombres -> callback.onExito(
                            AgregadorReportes.productosVendidos(filas, ticketsAnulados, fusionadoEn, nombres), leidos));
                })
                .addOnFailureListener(callback::onError);
    }

    private interface NombresCallback {
        void listo(Map<String, String> nombres);
    }

    /** Nombre actual de los productos que se quedaron; si falla, se usan los de los items. */
    private void leerNombres(FirebaseFirestore db, List<String> ids, NombresCallback callback) {
        List<Task<QuerySnapshot>> tareas = new ArrayList<>();
        for (int i = 0; i < ids.size(); i += 30) {
            tareas.add(db.collection("inventario_maestro")
                    .whereIn(FieldPath.documentId(), new ArrayList<>(ids.subList(i, Math.min(i + 30, ids.size()))))
                    .get());
        }
        Tasks.whenAllComplete(tareas).addOnSuccessListener(ignorado -> {
            Map<String, String> nombres = new HashMap<>();
            for (Task<QuerySnapshot> t : tareas) {
                if (!t.isSuccessful()) continue;
                for (DocumentSnapshot p : t.getResult().getDocuments()) {
                    if (p.getString("nombre") != null) nombres.put(p.getId(), p.getString("nombre"));
                }
            }
            callback.listo(nombres);
        });
    }

    /** ticket_id del item; si falta, el id del ticket padre (ventas/{id}/items/{item}). */
    @Nullable
    static String ticketDe(DocumentSnapshot item) {
        String ticketId = item.getString("ticket_id");
        if (ticketId != null) return ticketId;
        DocumentReference ticket = item.getReference().getParent().getParent();
        return ticket != null ? ticket.getId() : null;
    }

    private double num(Object o) { return o != null ? ((Number) o).doubleValue() : 0; }
    private int intDe(Object o) { return o != null ? ((Number) o).intValue() : 0; }
}