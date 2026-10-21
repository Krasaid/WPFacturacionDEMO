package com.nexbytes.wpfacturaciondemo.corte;

import androidx.annotation.Nullable;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.nexbytes.wpfacturaciondemo.WPApplication;
import com.nexbytes.wpfacturaciondemo.util.FechaUtils;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class CorteDiarioRepository {

    private FirebaseFirestore getDb() {
        if (WPApplication.getInstance() != null) {
            WPApplication.getInstance().inicializarFirebase();
        }
        return FirebaseFirestore.getInstance();
    }

    public interface ResumenCallback {
        void onExito(ResumenDiario resumen);
        void onError(Exception e);
    }

    public interface TopCallback {
        void onExito(List<VentaResumen> top);
        void onError(Exception e);
    }

    /** Resumen agregado del día. carritoId nulo = todos los carritos (vista Admin global). */
    public void obtenerResumenDelDia(@Nullable String carritoId, ResumenCallback callback) {
        Query query = construirQueryDelDia(carritoId);

        query.get()
                .addOnSuccessListener(snapshot -> {
                    ResumenDiario r = new ResumenDiario();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        Boolean anulada = doc.getBoolean("anulada");
                        if (Boolean.TRUE.equals(anulada)) continue;

                        r.setTotalVendido(r.getTotalVendido() + valorODouble(doc.get("total_ticket")));
                        r.setGananciaEmpresa(r.getGananciaEmpresa() + valorODouble(doc.get("ganancia_empresa_total")));
                        r.setGananciaVendedor(r.getGananciaVendedor() + valorODouble(doc.get("ganancia_vendedor_total")));
                        r.setCantidadVentas(r.getCantidadVentas() + 1);
                    }
                    callback.onExito(r);
                })
                .addOnFailureListener(callback::onError);
    }

    /**
     * Top N items del día por ganancia_vendedor, sin los de tickets anulados. Los items no llevan
     * el campo anulada: se descartan por ticket, consultando las ventas anuladas de hoy.
     */
    public void obtenerTopGananciaExtra(@Nullable String vendedorId, @Nullable String carritoId,
                                        int limite, TopCallback callback) {
        String hoy = FechaUtils.fechaHoyISO();
        Query items = getDb().collectionGroup("items")
                .whereEqualTo("fecha", hoy);
        // Solo igualdades: no necesita índice compuesto
        Query anuladas = getDb().collection("ventas")
                .whereEqualTo("fecha", hoy)
                .whereEqualTo("anulada", true);

        if (vendedorId != null) {
            items = items.whereEqualTo("vendedor_id", vendedorId);
            anuladas = anuladas.whereEqualTo("vendedor_id", vendedorId);
        }
        if (carritoId != null) {
            items = items.whereEqualTo("carrito_id", carritoId);
            anuladas = anuladas.whereEqualTo("carrito_id", carritoId);
        }

        Query itemsOrdenados = items.orderBy("ganancia_vendedor", Query.Direction.DESCENDING);
        anuladas.get()
                .addOnSuccessListener(snapshot -> {
                    Set<String> ticketsAnulados = new HashSet<>();
                    for (DocumentSnapshot venta : snapshot.getDocuments()) {
                        ticketsAnulados.add(venta.getId());
                    }
                    buscarTop(itemsOrdenados, null, ticketsAnulados, limite, new ArrayList<>(), callback);
                })
                .addOnFailureListener(callback::onError);
    }

    /** Pide páginas de {@code limite} items hasta juntar {@code limite} no anulados o agotar el día. */
    private void buscarTop(Query itemsOrdenados, @Nullable DocumentSnapshot despuesDe, Set<String> ticketsAnulados,
                           int limite, List<DocumentSnapshot> acumulados, TopCallback callback) {
        Query pagina = despuesDe != null ? itemsOrdenados.startAfter(despuesDe) : itemsOrdenados;

        pagina.limit(limite).get()
                .addOnSuccessListener(snapshot -> {
                    List<DocumentSnapshot> docs = snapshot.getDocuments();
                    acumulados.addAll(AgregadorReportes.primerosSinAnulados(docs,
                            ProductosVendidosRepository::ticketDe, ticketsAnulados, limite - acumulados.size()));

                    if (acumulados.size() < limite && docs.size() == limite) {
                        buscarTop(itemsOrdenados, docs.get(docs.size() - 1), ticketsAnulados, limite, acumulados, callback);
                        return;
                    }

                    List<VentaResumen> lista = new ArrayList<>();
                    for (DocumentSnapshot doc : acumulados) {
                        VentaResumen r = new VentaResumen();
                        r.setNombreProducto(doc.getString("nombre_producto"));
                        r.setVendedorNombre(doc.getString("vendedor_nombre"));
                        Double g = doc.getDouble("ganancia_vendedor");
                        r.setGananciaVendedor(g != null ? g : 0);
                        lista.add(r);
                    }
                    callback.onExito(lista);
                }).addOnFailureListener(callback::onError);
    }

    private Query construirQueryDelDia(@Nullable String carritoId) {
        Timestamp[] rango = FechaUtils.rangoDeHoy();

        Query query = getDb().collection("ventas")
                .whereGreaterThanOrEqualTo("timestamp", rango[0])
                .whereLessThan("timestamp", rango[1]);

        if (carritoId != null) {
            query = query.whereEqualTo("carrito_id", carritoId);
        }
        return query;
    }

    private double valorODouble(Object valor) {
        return valor != null ? ((Number) valor).doubleValue() : 0;
    }
}