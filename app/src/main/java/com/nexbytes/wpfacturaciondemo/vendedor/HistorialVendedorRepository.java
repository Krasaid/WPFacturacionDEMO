package com.nexbytes.wpfacturaciondemo.vendedor;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.nexbytes.wpfacturaciondemo.SessionManager;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class HistorialVendedorRepository {

    public interface FacturasCallback {
        void onExito(List<Venta> facturas);
        void onError(Exception e);
    }

    public void obtenerMisVentas(Date desde, Date hasta, FacturasCallback callback) {
        String uid = SessionManager.getInstance().getUid();

        FirebaseFirestore.getInstance().collection("ventas")
                .whereEqualTo("vendedor_id", uid)
                .whereGreaterThanOrEqualTo("timestamp", new Timestamp(desde))
                .whereLessThan("timestamp", new Timestamp(hasta))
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

    public interface ItemsPorTicketCallback {
        void onExito(Map<String, List<Venta.ItemVenta>> itemsPorTicket);
        void onError(Exception e);
    }

    public void obtenerItemsAgrupados(String fechaDesde, String fechaHasta,
                                      ItemsPorTicketCallback callback) {
        String uid = SessionManager.getInstance().getUid();
        FirebaseFirestore.getInstance()
                .collectionGroup("items")
                .whereEqualTo("vendedor_id", uid)
                .whereGreaterThanOrEqualTo("fecha", fechaDesde)
                .whereLessThan("fecha", fechaHasta)
                .limit(3000)
                .get()
                .addOnSuccessListener(snapshot -> {
                    Map<String, List<Venta.ItemVenta>> mapa = new HashMap<>();

                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        String ticketId = doc.getString("ticket_id");
                        if (ticketId == null) continue;

                        Venta.ItemVenta item = new Venta.ItemVenta();
                        item.nombreProducto = doc.getString("nombre_producto");
                        item.cantidad = doc.getLong("cantidad") != null
                                ? doc.getLong("cantidad").intValue() : 0;
                        item.precioVentaUnitario = num(doc.get("precio_venta_unitario"));
                        item.precioBaseUnitario = num(doc.get("precio_base_unitario"));
                        item.subtotal = num(doc.get("subtotal"));
                        item.gananciaVendedor = num(doc.get("ganancia_vendedor"));
                        item.descuentoPorcentaje = doc.getLong("descuento_porcentaje") != null
                                ? doc.getLong("descuento_porcentaje").intValue() : 0;

                        mapa.computeIfAbsent(ticketId, k -> new ArrayList<>()).add(item);
                    }
                    callback.onExito(mapa);
                })
                .addOnFailureListener(callback::onError);
    }

    private double num(Object o) { return o != null ? ((Number) o).doubleValue() : 0; }
}
