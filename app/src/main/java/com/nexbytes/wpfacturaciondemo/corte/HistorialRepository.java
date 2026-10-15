package com.nexbytes.wpfacturaciondemo.corte;

import androidx.annotation.Nullable;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.nexbytes.wpfacturaciondemo.vendedor.Venta;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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
                    lista.sort((a, b) -> b.getTimestamp().compareTo(a.getTimestamp()));
                    callback.onExito(lista);
                })
                .addOnFailureListener(callback::onError);
    }

    /** Solo totales — para año, sin descargar documentos. */
    public void obtenerTotales(Date desde, Date hasta, @Nullable String carritoId,
                                TotalesCallback callback) {
        construirQuery(desde, hasta, carritoId)
                .get()
                .addOnSuccessListener(snapshot -> {
                    ResumenDiario r = new ResumenDiario();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        Boolean anulada = doc.getBoolean("anulada");
                        if (Boolean.TRUE.equals(anulada)) continue;

                        r.setTotalVendido(r.getTotalVendido() + num(doc.get("total_ticket")));
                        r.setGananciaEmpresa(r.getGananciaEmpresa() + num(doc.get("ganancia_empresa_total")));
                        r.setGananciaVendedor(r.getGananciaVendedor() + num(doc.get("ganancia_vendedor_total")));
                        r.setCantidadVentas(r.getCantidadVentas() + 1);
                    }
                    callback.onExito(r);
                })
                .addOnFailureListener(callback::onError);
    }

    public interface ItemsPorTicketCallback {
        void onExito(Map<String, List<Venta.ItemVenta>> itemsPorTicket);
        void onError(Exception e);
    }

    /** Trae todos los items del período en una consulta y los agrupa por ticket_id. */
    public void obtenerItemsAgrupados(String fechaDesde, String fechaHasta,
                                      ItemsPorTicketCallback callback) {

        FirebaseFirestore.getInstance()
                .collectionGroup("items")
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
