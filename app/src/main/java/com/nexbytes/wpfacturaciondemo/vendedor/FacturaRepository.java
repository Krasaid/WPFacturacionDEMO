package com.nexbytes.wpfacturaciondemo.vendedor;

import android.util.Log;

import androidx.annotation.Nullable;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.nexbytes.wpfacturaciondemo.WPApplication;
import com.nexbytes.wpfacturaciondemo.util.Config;
import com.nexbytes.wpfacturaciondemo.util.FechaUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class FacturaRepository {

    private FirebaseFirestore getDb() {
        if (WPApplication.getInstance() != null) {
            WPApplication.getInstance().inicializarFirebase();
        }
        return FirebaseFirestore.getInstance();
    }

    public interface FacturasCallback {
        void onExito(List<Venta> facturas);
        void onError(Exception e);
    }

    public interface ItemsCallback {
        void onExito(List<Venta.ItemVenta> items);
        void onError(Exception e);
    }

    public interface ItemsPorTicketCallback {
        void onExito(Map<String, List<Venta.ItemVenta>> itemsPorTicket);
        void onError(Exception e);
    }

    /** vendedorId y carritoId son opcionales: null = sin filtrar por ese campo. */
    public void obtenerFacturasDelDia(@Nullable String vendedorId, @Nullable String carritoId,
                                       FacturasCallback callback) {
        Timestamp[] rango = FechaUtils.rangoDeHoy();
        Query query = getDb().collection("ventas")
                .whereGreaterThanOrEqualTo("timestamp", rango[0])
                .whereLessThan("timestamp", rango[1])
                .orderBy("timestamp", Query.Direction.DESCENDING);

        if (vendedorId != null) query = query.whereEqualTo("vendedor_id", vendedorId);
        if (carritoId != null)  query = query.whereEqualTo("carrito_id", carritoId);

        query.get()
                .addOnSuccessListener(snapshot -> {
                    List<Venta> facturas = new ArrayList<>();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        Venta v = Venta.desde(doc);
                        if (v.isAnulada()) continue;
                        facturas.add(v);
                    }
                    callback.onExito(facturas);
                })
                .addOnFailureListener(callback::onError);
    }

    public void obtenerFacturasDelDia(@Nullable String vendedorId, FacturasCallback callback) {
        obtenerFacturasDelDia(vendedorId, null, callback);
    }

    /** Trae TODOS los items del día en una sola consulta y los agrupa por ticket_id. */
    public void obtenerItemsDelDiaAgrupados(@Nullable String carritoId, ItemsPorTicketCallback callback) {
        Query query = getDb().collectionGroup("items")
                .whereEqualTo("fecha", FechaUtils.fechaHoyISO());

        if (carritoId != null) query = query.whereEqualTo("carrito_id", carritoId);

        query.get()
                .addOnSuccessListener(snapshot -> {
                    Map<String, List<Venta.ItemVenta>> mapa = new HashMap<>();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        String ticketId = doc.getString("ticket_id");
                        if (ticketId == null) continue;

                        Venta.ItemVenta item = new Venta.ItemVenta();
                        item.nombreProducto = doc.getString("nombre_producto");
                        Long cant = doc.getLong("cantidad");
                        item.cantidad = cant != null ? cant.intValue() : 0;
                        item.precioVentaUnitario = num(doc.get("precio_venta_unitario"));
                        item.precioBaseUnitario = num(doc.get("precio_base_unitario"));
                        item.subtotal = num(doc.get("subtotal"));
                        item.gananciaVendedor = num(doc.get("ganancia_vendedor"));

                        mapa.computeIfAbsent(ticketId, k -> new ArrayList<>()).add(item);
                    }
                    callback.onExito(mapa);
                })
                .addOnFailureListener(e -> {
                    if (Config.DEBUG) Log.e("WP_DESGLOSE", "Error trayendo items (carritoId=" + carritoId + ")", e);
                    callback.onError(e);
                });
    }

    public void cargarItems(String ticketId, ItemsCallback callback) {
        getDb().collection("ventas").document(ticketId)
                .collection("items").get()
                .addOnSuccessListener(snap -> {
                    List<Venta.ItemVenta> items = new ArrayList<>();
                    for (DocumentSnapshot doc : snap.getDocuments()) {
                        Venta.ItemVenta i = new Venta.ItemVenta();
                        i.nombreProducto = doc.getString("nombre_producto");
                        Long cant = doc.getLong("cantidad");
                        i.cantidad = cant != null ? cant.intValue() : 0;
                        i.precioVentaUnitario = num(doc.get("precio_venta_unitario"));
                        i.subtotal = num(doc.get("subtotal"));
                        items.add(i);
                    }
                    callback.onExito(items);
                })
                .addOnFailureListener(callback::onError);
    }

    private static double num(Object o) { return o != null ? ((Number) o).doubleValue() : 0; }
}
