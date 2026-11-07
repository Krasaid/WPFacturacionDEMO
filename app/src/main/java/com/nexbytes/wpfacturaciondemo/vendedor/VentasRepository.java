package com.nexbytes.wpfacturaciondemo.vendedor;

import android.util.Log;

import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.Source;
import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.SessionManager;
import com.nexbytes.wpfacturaciondemo.WPApplication;
import com.nexbytes.wpfacturaciondemo.inventario.MovimientoMaestro;
import com.nexbytes.wpfacturaciondemo.inventario.MovimientoStock;
import com.nexbytes.wpfacturaciondemo.inventario.MovimientosRepository;
import com.nexbytes.wpfacturaciondemo.util.Config;
import com.nexbytes.wpfacturaciondemo.util.FechaUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class VentasRepository {

    private final FirebaseFirestore firestore;
    private final SessionManager sesion;

    public VentasRepository() {
        this(firestorePorDefecto(), SessionManager.getInstance());
    }

    /** Permite indicar otra instancia de Firestore y otra sesión; la app usa el constructor sin argumentos. */
    public VentasRepository(FirebaseFirestore firestore, SessionManager sesion) {
        this.firestore = firestore;
        this.sesion = sesion;
    }

    private static FirebaseFirestore firestorePorDefecto() {
        if (WPApplication.getInstance() != null) {
            WPApplication.getInstance().inicializarFirebase();
        }
        return FirebaseFirestore.getInstance();
    }

    private FirebaseFirestore getDb() {
        return firestore;
    }

    public interface VentaCallback {
        void onExito(String ticketId);
        /** errorDeRed: la venta pudo haberse guardado; reintentar con el mismo id es seguro. */
        void onError(String mensaje, boolean errorDeRed);
    }

    /** Id para una venta nueva. El cliente lo reutiliza en cada reintento de la misma venta. */
    public String nuevoIdVenta() {
        return getDb().collection("ventas").document().getId();
    }

    /**
     * Idempotente por ventaId: si ventas/{ventaId} ya existe y es de este vendedor, no escribe
     * nada y devuelve éxito. Así ni el reintento del usuario ni el del SDK descuentan dos veces.
     */
    public void crearTicket(String ventaId, List<ItemTicket> items, VentaCallback callback) {
        SessionManager session = sesion;
        String carritoId = session.getCarritoActivoId();

        if (carritoId == null) {
            callback.onError("No hay un carrito activo.", false);
            return;
        }

        DocumentReference refVenta = getDb().collection("ventas").document(ventaId);

        // El stock se valida y descuenta por producto, aunque el ticket traiga dos líneas del mismo
        Map<String, Long> cantidadPorProducto = ReglasVenta.sumarPorProducto(items,
                ItemTicket::getProductoId, ItemTicket::getCantidad);
        Map<String, String> nombrePorProducto = new HashMap<>();
        for (ItemTicket item : items) {
            nombrePorProducto.put(item.getProductoId(), item.getNombreProducto());
        }

        getDb().runTransaction(transaction -> {
            // Primero la venta: si un intento anterior ya se guardó, no se repite nada
            DocumentSnapshot snapVenta = transaction.get(refVenta);
            if (snapVenta.exists()) {
                if (session.getUid() != null && session.getUid().equals(snapVenta.getString("vendedor_id"))) {
                    if (Config.DEBUG) Log.d("WP_VENTA", "Venta " + ventaId + " ya guardada; reintento sin cambios");
                    return null;
                }
                throw new FirebaseFirestoreException("El id de venta ya está en uso.",
                        FirebaseFirestoreException.Code.PERMISSION_DENIED);
            }

            Map<String, DocumentSnapshot> snapshots = new HashMap<>();
            for (String sku : cantidadPorProducto.keySet()) {
                DocumentSnapshot snap = transaction.get(refStockPara(carritoId, sku));
                if (!snap.exists()) {
                    // Si el admin lo fusionó con otro producto, su stock pasó al otro código
                    DocumentSnapshot maestro = transaction.get(getDb().collection("inventario_maestro").document(sku));
                    if (maestro.getString("fusionado_en") != null) {
                        throw new FirebaseFirestoreException(texto(R.string.producto_unificado_ticket),
                                FirebaseFirestoreException.Code.NOT_FOUND);
                    }
                    throw new FirebaseFirestoreException("Producto no existe en el carrito.",
                            FirebaseFirestoreException.Code.NOT_FOUND);
                }
                snapshots.put(sku, snap);
            }

            // OUT_OF_RANGE e INVALID_ARGUMENT no los reintenta el SDK (ABORTED sí, 5 veces)
            Map<String, Long> disponiblePorProducto = new HashMap<>();
            for (Map.Entry<String, Long> entrada : cantidadPorProducto.entrySet()) {
                Long cd = snapshots.get(entrada.getKey()).getLong("cantidad_disponible");
                long disponible = cd != null ? cd : 0;
                if (disponible < entrada.getValue()) {
                    throw new FirebaseFirestoreException("Stock insuficiente de " + nombrePorProducto.get(entrada.getKey()),
                            FirebaseFirestoreException.Code.OUT_OF_RANGE);
                }
                disponiblePorProducto.put(entrada.getKey(), disponible);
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

                double precioBaseUnitario = snap.getDouble("precio_base_congelado") != null ? snap.getDouble("precio_base_congelado") : 0;

                // Redondeo explícito a 2 decimales para evitar problemas de precisión en coma flotante con Firestore
                double precioFinalUnitario = Math.round(item.getPrecioFinal() * 100.0) / 100.0;

                if (precioFinalUnitario < precioBaseUnitario) {
                    throw new FirebaseFirestoreException("Precio inválido para " + item.getNombreProducto(),
                            FirebaseFirestoreException.Code.INVALID_ARGUMENT);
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
            }

            // Un movimiento por producto (las líneas del mismo producto ya vienen sumadas)
            int indiceMovimiento = 0;
            for (Map.Entry<String, Long> entrada : cantidadPorProducto.entrySet()) {
                String sku = entrada.getKey();
                long antes = disponiblePorProducto.get(sku);
                long despues = antes - entrada.getValue();
                transaction.update(refStockPara(carritoId, sku), "cantidad_disponible", despues);
                transaction.set(
                        MovimientosRepository.ref(getDb(), carritoId, MovimientoStock.idVenta(ventaId, indiceMovimiento++)),
                        MovimientosRepository.datos(sesion, MovimientoStock.VENTA, sku, nombrePorProducto.get(sku),
                                entrada.getValue(), antes, despues, ventaId));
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

            for (int i = 0; i < itemsVenta.size(); i++) {
                Map<String, Object> itemVenta = itemsVenta.get(i);
                itemVenta.put("ticket_id", refVenta.getId());
                itemVenta.put("vendedor_id", session.getUid());
                itemVenta.put("vendedor_nombre", session.getNombre());
                itemVenta.put("carrito_id", carritoId);
                itemVenta.put("fecha", FechaUtils.fechaHoyISO());
                DocumentReference refItem = refVenta.collection("items").document(ReglasVenta.idItem(i));
                transaction.set(refItem, itemVenta);
            }

            return null;
        }).addOnSuccessListener(v -> callback.onExito(refVenta.getId()))
          .addOnFailureListener(e -> {
              if (Config.DEBUG) Log.e("WP_VENTA", "Fallo al crear ticket " + ventaId, e);
              boolean errorDeRed = e instanceof FirebaseFirestoreException
                      && esErrorDeRed(((FirebaseFirestoreException) e).getCode());
              callback.onError(e.getMessage(), errorDeRed);
          });
    }

    public interface ComprobacionCallback {
        void onGuardada();
        void onNoGuardada();
        /** No se pudo preguntar al servidor (sin conexión u otro error): no se sabe. */
        void onSinRespuesta();
    }

    /** Pregunta al servidor (nunca a la caché) si ventas/{ventaId} existe. */
    public void comprobarVenta(String ventaId, ComprobacionCallback callback) {
        getDb().collection("ventas").document(ventaId).get(Source.SERVER)
                .addOnSuccessListener(doc -> {
                    if (doc.exists()) callback.onGuardada();
                    else callback.onNoGuardada();
                })
                .addOnFailureListener(e -> {
                    if (Config.DEBUG) Log.e("WP_VENTA", "No se pudo comprobar la venta " + ventaId, e);
                    callback.onSinRespuesta();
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

                    // Dos líneas del mismo producto devuelven la suma, no solo la última
                    Map<String, Long> devolverPorProducto = ReglasVenta.sumarPorProducto(
                            itemsSnap.getDocuments(),
                            itemDoc -> itemDoc.getString("producto_id"),
                            itemDoc -> itemDoc.getLong("cantidad") != null ? itemDoc.getLong("cantidad") : 0);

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
                        boolean esAdmin = "ADMIN".equals(sesion.getRol());

                        if (!esAdmin) {
                            String carritoActual = sesion.getCarritoActivoId();
                            if (carritoVenta == null || !carritoVenta.equals(carritoActual)) {
                                throw new FirebaseFirestoreException(
                                        "Esta venta es de otro carrito. Pide al administrador que la anule.",
                                        FirebaseFirestoreException.Code.PERMISSION_DENIED);
                            }
                        }

                        String carritoId = carritoVenta;

                        // Leer todo antes de escribir: stock del carrito y, si el producto ya
                        // fue retirado (solo admin), el inventario maestro que recibe las unidades
                        Map<String, DocumentSnapshot> stockActual = new HashMap<>();
                        Map<String, DocumentSnapshot> maestroActual = new HashMap<>();
                        for (String sku : devolverPorProducto.keySet()) {
                            DocumentSnapshot snapStock = transaction.get(refStockPara(carritoId, sku));
                            if (snapStock.exists()) {
                                stockActual.put(sku, snapStock);
                                continue;
                            }
                            if (!esAdmin) {
                                throw new FirebaseFirestoreException(
                                        texto(R.string.anular_producto_retirado),
                                        FirebaseFirestoreException.Code.PERMISSION_DENIED);
                            }
                            DocumentSnapshot snapMaestro = transaction.get(
                                    db.collection("inventario_maestro").document(sku));
                            if (!snapMaestro.exists()) {
                                throw new FirebaseFirestoreException(
                                        texto(R.string.anular_producto_sin_inventario, sku),
                                        FirebaseFirestoreException.Code.NOT_FOUND);
                            }
                            maestroActual.put(sku, snapMaestro);
                        }

                        // Devolver las unidades: al carrito, o al almacén si ya no está en el carrito.
                        // Cada devolución deja su movimiento en el historial del carrito.
                        int indiceMovimiento = 0;
                        for (Map.Entry<String, Long> entrada : devolverPorProducto.entrySet()) {
                            String sku = entrada.getKey();
                            long cantidad = entrada.getValue();
                            String movimientoId = MovimientoStock.idAnulacion(ticketId, indiceMovimiento++);
                            Map<String, Object> movimiento;

                            DocumentSnapshot snapStock = stockActual.get(sku);
                            if (snapStock != null) {
                                Long cd = snapStock.getLong("cantidad_disponible");
                                long actual = cd != null ? cd : 0;
                                transaction.update(refStockPara(carritoId, sku), "cantidad_disponible", actual + cantidad);
                                movimiento = MovimientosRepository.datos(sesion, MovimientoStock.ANULACION, sku,
                                        snapStock.getString("nombre_producto"), cantidad, actual, actual + cantidad, ticketId);
                            } else {
                                DocumentSnapshot snapMaestro = maestroActual.get(sku);
                                Long sa = snapMaestro.getLong("stock_almacen");
                                long almacen = sa != null ? sa : 0;
                                transaction.update(snapMaestro.getReference(), "stock_almacen", almacen + cantidad);
                                transaction.set(MovimientosRepository.refMaestro(db, sku, movimientoId),
                                        MovimientosRepository.datosMaestro(sesion, MovimientoMaestro.ANULACION,
                                                cantidad, almacen, almacen + cantidad, ticketId, carritoId));
                                movimiento = MovimientosRepository.datos(sesion, MovimientoStock.ANULACION, sku,
                                        snapMaestro.getString("nombre"), cantidad, almacen, almacen + cantidad, ticketId);
                                movimiento.put("al_almacen", true);
                            }
                            transaction.set(MovimientosRepository.ref(db, carritoId, movimientoId), movimiento);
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

    /**
     * Errores en los que el servidor pudo haber guardado la venta aunque el teléfono no recibió
     * la confirmación. Reintentar con el mismo id de venta es seguro.
     */
    private static boolean esErrorDeRed(FirebaseFirestoreException.Code codigo) {
        return codigo == FirebaseFirestoreException.Code.UNAVAILABLE
                || codigo == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED;
    }

    private static String texto(int resId, Object... args) {
        WPApplication app = WPApplication.getInstance();
        return app != null ? app.getString(resId, args) : "";
    }
}
