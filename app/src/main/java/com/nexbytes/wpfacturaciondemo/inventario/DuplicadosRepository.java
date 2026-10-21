package com.nexbytes.wpfacturaciondemo.inventario;

import android.util.Log;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.AggregateQuerySnapshot;
import com.google.firebase.firestore.AggregateSource;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldPath;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.Source;
import com.nexbytes.wpfacturaciondemo.WPApplication;
import com.nexbytes.wpfacturaciondemo.util.Config;

import java.text.Collator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Revisión de productos duplicados de inventario_maestro (solo lectura, solo admin). */
public class DuplicadosRepository {

    /** Tope del conteo de líneas de venta por producto: basta para comparar y limita lecturas. */
    public static final int LIMITE_VENTAS = 500;
    /** Máximo de valores de un whereIn en Firestore. */
    private static final int LOTE_IN = 30;

    private FirebaseFirestore getDb() {
        if (WPApplication.getInstance() != null) {
            WPApplication.getInstance().inicializarFirebase();
        }
        return FirebaseFirestore.getInstance();
    }

    public interface RevisionCallback {
        void onExito(List<GrupoDuplicados> grupos);
        void onError(Exception e);
    }

    /**
     * Agrupa los productos activos por nombre comparable (sin los pares marcados como
     * "no son el mismo") y completa cada uno con sus unidades por carrito, ventas y catálogo.
     */
    public void cargarRevision(RevisionCallback callback) {
        FirebaseFirestore db = getDb();
        Task<QuerySnapshot> tareaProductos = db.collection("inventario_maestro")
                .whereEqualTo("activo", true).get(Source.SERVER);
        Task<QuerySnapshot> tareaCarritos = db.collection("carritos").get(Source.SERVER);

        Tasks.whenAllSuccess(tareaProductos, tareaCarritos)
                .addOnSuccessListener(ignorado -> {
                    List<ProductoInventario> productos = new ArrayList<>();
                    for (DocumentSnapshot doc : tareaProductos.getResult().getDocuments()) {
                        productos.add(ProductoInventario.desde(doc));
                    }
                    Collator collator = Collator.getInstance(Locale.forLanguageTag("es-SV"));
                    collator.setStrength(Collator.PRIMARY);
                    productos.sort((a, b) -> collator.compare(
                            a.getNombre() != null ? a.getNombre() : "",
                            b.getNombre() != null ? b.getNombre() : ""));

                    List<DetectorDuplicados.Grupo<ProductoInventario>> grupos = DetectorDuplicados.agrupar(
                            productos, ProductoInventario::getSku, ProductoInventario::getNombre,
                            ProductoInventario::getNoDuplicadoDe);

                    if (grupos.isEmpty()) {
                        callback.onExito(new ArrayList<>());
                        return;
                    }
                    completar(db, grupos, tareaCarritos.getResult().getDocuments(), callback);
                })
                .addOnFailureListener(callback::onError);
    }

    private void completar(FirebaseFirestore db, List<DetectorDuplicados.Grupo<ProductoInventario>> grupos,
                           List<DocumentSnapshot> carritos, RevisionCallback callback) {
        Set<String> ids = new LinkedHashSet<>();
        for (DetectorDuplicados.Grupo<ProductoInventario> g : grupos) {
            for (ProductoInventario p : g.getProductos()) ids.add(p.getSku());
        }
        List<String> listaIds = new ArrayList<>(ids);

        // Stock de esos productos en cada carrito (por lotes de whereIn)
        List<Task<QuerySnapshot>> tareasStock = new ArrayList<>();
        List<DocumentSnapshot> carritoDeTarea = new ArrayList<>();
        for (DocumentSnapshot carrito : carritos) {
            for (int i = 0; i < listaIds.size(); i += LOTE_IN) {
                List<String> lote = listaIds.subList(i, Math.min(i + LOTE_IN, listaIds.size()));
                tareasStock.add(carrito.getReference().collection("stock")
                        .whereIn(FieldPath.documentId(), new ArrayList<>(lote))
                        .get(Source.SERVER));
                carritoDeTarea.add(carrito);
            }
        }

        Map<String, Task<AggregateQuerySnapshot>> tareasVentas = new HashMap<>();
        Map<String, Task<DocumentSnapshot>> tareasCatalogo = new HashMap<>();
        for (String id : listaIds) {
            tareasVentas.put(id, db.collectionGroup("items")
                    .whereEqualTo("producto_id", id)
                    .limit(LIMITE_VENTAS)
                    .count()
                    .get(AggregateSource.SERVER));
            tareasCatalogo.put(id, db.collection("catalogo_publico").document(id).get(Source.SERVER));
        }

        List<Task<?>> todas = new ArrayList<>(tareasStock);
        todas.addAll(tareasVentas.values());
        todas.addAll(tareasCatalogo.values());

        Tasks.whenAllComplete(todas).addOnSuccessListener(ignorado -> {
            // Sin las unidades por carrito no se puede decidir: eso sí es error
            Map<String, List<FichaDuplicado.EnCarrito>> porProducto = new HashMap<>();
            for (int i = 0; i < tareasStock.size(); i++) {
                Task<QuerySnapshot> t = tareasStock.get(i);
                if (!t.isSuccessful()) {
                    callback.onError(t.getException());
                    return;
                }
                DocumentSnapshot carrito = carritoDeTarea.get(i);
                String nombreCarrito = carrito.getString("nombre") != null ? carrito.getString("nombre") : carrito.getId();
                for (DocumentSnapshot stock : t.getResult().getDocuments()) {
                    Long cd = stock.getLong("cantidad_disponible");
                    porProducto.computeIfAbsent(stock.getId(), k -> new ArrayList<>())
                            .add(new FichaDuplicado.EnCarrito(carrito.getId(), nombreCarrito, cd != null ? cd : 0));
                }
            }

            List<GrupoDuplicados> resultado = new ArrayList<>();
            for (DetectorDuplicados.Grupo<ProductoInventario> g : grupos) {
                List<FichaDuplicado> fichas = new ArrayList<>();
                long[] ventas = new long[g.getProductos().size()];
                long[] stockTotal = new long[g.getProductos().size()];

                for (int i = 0; i < g.getProductos().size(); i++) {
                    ProductoInventario p = g.getProductos().get(i);
                    String id = p.getSku();

                    // Ventas y catálogo son informativos: si fallan se muestran como desconocidos
                    Task<AggregateQuerySnapshot> tv = tareasVentas.get(id);
                    long nVentas = tv != null && tv.isSuccessful() ? tv.getResult().getCount() : -1;
                    if (tv != null && !tv.isSuccessful() && Config.DEBUG) {
                        Log.e("WP_DUPLICADOS", "No se pudieron contar las ventas de " + id, tv.getException());
                    }
                    Task<DocumentSnapshot> tc = tareasCatalogo.get(id);
                    Boolean enCatalogo = tc != null && tc.isSuccessful()
                            ? (tc.getResult().exists() && Boolean.TRUE.equals(tc.getResult().getBoolean("activo")))
                            : null;

                    List<FichaDuplicado.EnCarrito> enCarritos = porProducto.get(id);
                    FichaDuplicado ficha = new FichaDuplicado(p,
                            enCarritos != null ? enCarritos : new ArrayList<>(),
                            nVentas, nVentas >= LIMITE_VENTAS, enCatalogo);
                    fichas.add(ficha);
                    ventas[i] = Math.max(nVentas, 0);
                    stockTotal[i] = ficha.getStockTotal();
                }
                resultado.add(new GrupoDuplicados(fichas, g.isPosible(),
                        DetectorDuplicados.indiceQueSeQueda(ventas, stockTotal)));
            }
            callback.onExito(resultado);
        });
    }
}
