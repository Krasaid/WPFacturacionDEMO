package com.nexbytes.wpfacturaciondemo.vendedor;

import android.util.Log;

import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.nexbytes.wpfacturaciondemo.SessionManager;
import com.nexbytes.wpfacturaciondemo.WPApplication;
import com.nexbytes.wpfacturaciondemo.util.Config;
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
            double costoTotalTicket = 0;
            boolean costoIncompleto = false;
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

                double precioCompra = snap.getDouble("precio_compra_congelado") != null
                        ? snap.getDouble("precio_compra_congelado") : 0;
                double costoLinea = Math.round(precioCompra * item.getCantidad() * 100.0) / 100.0;
                double gananciaNetaLinea = Math.round((gananciaEmpresa - costoLinea) * 100.0) / 100.0;
                if (precioCompra <= 0) costoIncompleto = true;
                costoTotalTicket += costoLinea;

                totalTicket += subtotal;
                gananciaEmpresaTotal += gananciaEmpresa;
                gananciaVendedorTotal += gananciaVendedor;

                if (resumenNombres.length() > 0) {
                    resumenNombres.append(", ");
                }
                resumenNombres.append(item.getNombreProducto()).append(" (x").append(item.getCantidad()).append(")");

                if (Config.DEBUG) Log.d("WP_VENTA", "sku=" + item.getProductoId()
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
                mapItem.put("precio_compra_unitario", precioCompra);
                mapItem.put("costo_total", costoLinea);
                mapItem.put("ganancia_neta_empresa", gananciaNetaLinea);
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
            costoTotalTicket = Math.round(costoTotalTicket * 100.0) / 100.0;
            venta.put("costo_total", costoTotalTicket);
            venta.put("ganancia_neta_total", Math.round((gananciaEmpresaTotal - costoTotalTicket) * 100.0) / 100.0);
            venta.put("costo_incompleto", costoIncompleto);
            venta.put("resumen_productos", resumenNombres.toString());
            venta.put("impreso", false);
            venta.put("anulada", false);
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
          .addOnFailureListener(e -> {
              if (Config.DEBUG) Log.e("WP_VENTA", "Fallo al crear ticket", e);
              callback.onError(e.getMessage());
          });
    }

    public interface SimpleCallback {
        void onExito();
        void onError(String mensaje);
    }

    public void anularVenta(String ticketId, SimpleCallback callback) {
        FirebaseFirestore db = getDb();
        DocumentReference refVenta = db.collection("ventas").document(ticketId);

        // Los items se leen fuera de la transacción (subcolección)
        refVenta.collection("items").get()
                .addOnSuccessListener(itemsSnap -> {

                    db.runTransaction(transaction -> {
                        DocumentSnapshot snapVenta = transaction.get(refVenta);

                        if (!snapVenta.exists()) {
                            throw new FirebaseFirestoreException("La venta no existe",
                                    FirebaseFirestoreException.Code.NOT_FOUND);
                        }
                        if (Boolean.TRUE.equals(snapVenta.getBoolean("anulada"))) {
                            throw new FirebaseFirestoreException("Esta venta ya fue anulada",
                                    FirebaseFirestoreException.Code.ABORTED);
                        }

                        // Solo el mismo día
                        String fechaVenta = snapVenta.getString("fecha");
                        if (!FechaUtils.fechaHoyISO().equals(fechaVenta)) {
                            throw new FirebaseFirestoreException(
                                    "Solo puedes anular ventas del mismo día",
                                    FirebaseFirestoreException.Code.PERMISSION_DENIED);
                        }

                        String carritoVenta = snapVenta.getString("carrito_id");
                        boolean esAdmin = "ADMIN".equals(SessionManager.getInstance().getRol());

                        if (!esAdmin) {
                            String carritoActual = SessionManager.getInstance().getCarritoActivoId();
                            if (carritoVenta == null || !carritoVenta.equals(carritoActual)) {
                                throw new FirebaseFirestoreException(
                                        "Esta venta es de otro carrito. Pide al administrador que la anule.",
                                        FirebaseFirestoreException.Code.PERMISSION_DENIED);
                            }
                        }

                        String carritoId = carritoVenta;

                        // Leer todo el stock antes de escribir
                        Map<String, DocumentSnapshot> stockActual = new HashMap<>();
                        for (DocumentSnapshot itemDoc : itemsSnap.getDocuments()) {
                            String sku = itemDoc.getString("producto_id");
                            if (sku == null) continue;
                            DocumentReference refStock = db.collection("carritos").document(carritoId)
                                    .collection("stock").document(sku);
                            stockActual.put(sku, transaction.get(refStock));
                        }

                        // Devolver las unidades al carrito
                        for (DocumentSnapshot itemDoc : itemsSnap.getDocuments()) {
                            String sku = itemDoc.getString("producto_id");
                            if (sku == null) continue;

                            DocumentSnapshot snapStock = stockActual.get(sku);
                            if (snapStock == null || !snapStock.exists()) continue;

                            long actual = snapStock.getLong("cantidad_disponible") != null
                                    ? snapStock.getLong("cantidad_disponible") : 0;
                            long cantidad = itemDoc.getLong("cantidad") != null
                                    ? itemDoc.getLong("cantidad") : 0;

                            DocumentReference refStock = db.collection("carritos").document(carritoId)
                                    .collection("stock").document(sku);
                            transaction.update(refStock, "cantidad_disponible", actual + cantidad);
                        }

                        Map<String, Object> cambios = new HashMap<>();
                        cambios.put("anulada", true);
                        cambios.put("anulada_en", FieldValue.serverTimestamp());
                        transaction.update(refVenta, cambios);

                        return null;
                    }).addOnSuccessListener(v -> callback.onExito())
                            .addOnFailureListener(e -> callback.onError(e.getMessage()));
                })
                .addOnFailureListener(e -> callback.onError("No se pudieron leer los productos"));
    }

    private DocumentReference refStockPara(String carritoId, String sku) {
        return getDb().collection("carritos").document(carritoId)
                .collection("stock").document(sku);
    }
}
