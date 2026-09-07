package com.nexbytes.wpfacturaciondemo.vendedor;

import android.util.Log;

import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.nexbytes.wpfacturaciondemo.SessionManager;
import com.nexbytes.wpfacturaciondemo.WPApplication;
import com.nexbytes.wpfacturaciondemo.util.FechaUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class VentasRepository {

    private FirebaseFirestore getDb() {
        if (WPApplication.getInstance() != null) {
            WPApplication.getInstance().inicializarFirebase();
        }
        return FirebaseFirestore.getInstance();
    }

    public interface VentaCallback {
        void onExito(String ticketId);
        void onError(String mensaje);
    }

    public void crearTicket(List<ItemTicket> items, VentaCallback callback) {
        SessionManager session = SessionManager.getInstance();
        String carritoId = session.getCarritoActivoId();

        if (carritoId == null) {
            callback.onError("No hay un carrito activo.");
            return;
        }

        DocumentReference refVenta = getDb().collection("ventas").document();
        List<DocumentReference> refsStock = new ArrayList<>();

        for (ItemTicket item : items) {
            refsStock.add(getDb().collection("carritos").document(carritoId)
                    .collection("stock").document(item.getProductoId()));
        }

        getDb().runTransaction(transaction -> {
            Map<String, DocumentSnapshot> snapshots = new HashMap<>();
            for (DocumentReference ref : refsStock) {
                DocumentSnapshot snap = transaction.get(ref);
                if (!snap.exists()) {
                    throw new FirebaseFirestoreException("Producto no existe en el carrito.",
                            FirebaseFirestoreException.Code.NOT_FOUND);
                }
                snapshots.put(ref.getId(), snap);
            }

            double totalTicket = 0;
            double gananciaEmpresaTotal = 0;
            double gananciaVendedorTotal = 0;
            List<Map<String, Object>> itemsVenta = new ArrayList<>();
            StringBuilder resumenNombres = new StringBuilder();

            for (ItemTicket item : items) {
                DocumentSnapshot snap = snapshots.get(item.getProductoId());
                long disponible = snap.getLong("cantidad_disponible") != null ? snap.getLong("cantidad_disponible") : 0;

                if (disponible < item.getCantidad()) {
                    throw new FirebaseFirestoreException("Stock insuficiente de " + item.getNombreProducto(),
                            FirebaseFirestoreException.Code.ABORTED);
                }

                double precioBaseUnitario = snap.getDouble("precio_base_congelado") != null ? snap.getDouble("precio_base_congelado") : 0;

                // Redondeo explícito a 2 decimales para evitar problemas de precisión en coma flotante con Firestore
                double precioFinalUnitario = Math.round(item.getPrecioFinal() * 100.0) / 100.0;

                if (precioFinalUnitario < precioBaseUnitario) {
                    throw new FirebaseFirestoreException("Precio inválido para " + item.getNombreProducto(),
                            FirebaseFirestoreException.Code.ABORTED);
                }

                double subtotal = Math.round(item.getCantidad() * precioFinalUnitario * 100.0) / 100.0;
                double gananciaEmpresa = Math.round(item.getCantidad() * precioBaseUnitario * 100.0) / 100.0;
                double gananciaVendedor = Math.round((subtotal - gananciaEmpresa) * 100.0) / 100.0;

                totalTicket += subtotal;
                gananciaEmpresaTotal += gananciaEmpresa;
                gananciaVendedorTotal += gananciaVendedor;

                if (resumenNombres.length() > 0) {
                    resumenNombres.append(", ");
                }
                resumenNombres.append(item.getNombreProducto()).append(" (x").append(item.getCantidad()).append(")");

                Log.d("WP_VENTA", "sku=" + item.getProductoId()
                        + " precioFinal=" + precioFinalUnitario
                        + " cantidad=" + item.getCantidad()
                        + " subtotal=" + subtotal
                        + " descuento=" + item.getDescuentoEfectivo());

                Map<String, Object> mapItem = new HashMap<>();
                mapItem.put("producto_id", item.getProductoId());
                mapItem.put("nombre_producto", item.getNombreProducto());
                mapItem.put("cantidad", item.getCantidad());
                mapItem.put("precio_base_unitario", precioBaseUnitario);
                mapItem.put("precio_venta_unitario", precioFinalUnitario);
                mapItem.put("precio_lista_unitario", item.getPrecioVentaUnitario());
                mapItem.put("descuento_porcentaje", item.getDescuentoEfectivo());
                mapItem.put("descuento_monto", Math.round((item.getPrecioVentaUnitario() - precioFinalUnitario) * item.getCantidad() * 100.0) / 100.0);
                mapItem.put("subtotal", subtotal);
                mapItem.put("ganancia_empresa", gananciaEmpresa);
                mapItem.put("ganancia_vendedor", gananciaVendedor);
                itemsVenta.add(mapItem);

                transaction.update(refStockPara(carritoId, item.getProductoId()), "cantidad_disponible", disponible - item.getCantidad());
            }

            Map<String, Object> venta = new HashMap<>();
            venta.put("vendedor_id", session.getUid());
            venta.put("vendedor_nombre", session.getNombre());
            venta.put("carrito_id", carritoId);
            venta.put("timestamp", FieldValue.serverTimestamp());
            venta.put("fecha", FechaUtils.fechaHoyISO());
            venta.put("total_ticket", Math.round(totalTicket * 100.0) / 100.0);
            venta.put("ganancia_empresa_total", Math.round(gananciaEmpresaTotal * 100.0) / 100.0);
            venta.put("ganancia_vendedor_total", Math.round(gananciaVendedorTotal * 100.0) / 100.0);
            venta.put("resumen_productos", resumenNombres.toString());
            venta.put("impreso", false);
            transaction.set(refVenta, venta);

            for (Map<String, Object> itemVenta : itemsVenta) {
                itemVenta.put("ticket_id", refVenta.getId());
                itemVenta.put("vendedor_id", session.getUid());
                itemVenta.put("vendedor_nombre", session.getNombre());
                itemVenta.put("carrito_id", carritoId);
                itemVenta.put("fecha", FechaUtils.fechaHoyISO());
                DocumentReference refItem = refVenta.collection("items").document();
                transaction.set(refItem, itemVenta);
            }

            return null;
        }).addOnSuccessListener(v -> callback.onExito(refVenta.getId()))
          .addOnFailureListener(e -> callback.onError(e.getMessage()));
    }

    private DocumentReference refStockPara(String carritoId, String sku) {
        return getDb().collection("carritos").document(carritoId)
                .collection("stock").document(sku);
    }
}