package com.nexbytes.wpfacturaciondemo.inventario;

import androidx.annotation.Nullable;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.Source;
import com.nexbytes.wpfacturaciondemo.WPApplication;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Lectura de la bitácora de stock para el panel del admin: bodega (inventario_maestro/{id}/movimientos)
 * y carritos (carritos/{c}/movimientos). Solo lee; los movimientos son inmutables.
 *
 * Sin filtros de producto ni de lugar usa la consulta de grupo "movimientos", que trae las dos
 * bitácoras juntas y en orden. Las reglas e índices que necesita están en docs/reglas-panel-bitacora.md.
 */
public class BitacoraRepository {

    public static final int PAGINA = 50;
    /** Pedidos al servidor por página cuando los filtros locales descartan mucho. */
    private static final int MAX_PEDIDOS_POR_PAGINA = 6;
    private static final int LOTE_LECTURA = 500;
    private static final int PRODUCTOS_EN_PARALELO = 8;

    private final FirebaseFirestore db;
    private final int tamanoPagina;

    public BitacoraRepository() {
        this(firestorePorDefecto(), PAGINA);
    }

    /** Permite indicar otra instancia de Firestore y otro tamaño de página (pruebas). */
    public BitacoraRepository(FirebaseFirestore db, int tamanoPagina) {
        this.db = db;
        this.tamanoPagina = tamanoPagina;
    }

    private static FirebaseFirestore firestorePorDefecto() {
        if (WPApplication.getInstance() != null) WPApplication.getInstance().inicializarFirebase();
        return FirebaseFirestore.getInstance();
    }

    // ------------------------------------------------------------ nombres

    /** Nombres de productos, carritos y usuarios, y el stock de bodega. */
    public static final class Catalogos {
        public final Map<String, String> productos = new LinkedHashMap<>();
        public final Set<String> productosActivos = new HashSet<>();
        public final Map<String, Long> stockAlmacen = new HashMap<>();
        public final Map<String, String> carritos = new LinkedHashMap<>();
        public final Map<String, String> usuarios = new LinkedHashMap<>();
        /** fusionado_en de cada producto que lo tiene. */
        public final Map<String, String> fusionadoEn = new HashMap<>();

        public String nombreProducto(RegistroBitacora r) {
            String nombre = productos.get(r.getProductoId());
            return nombre != null ? nombre : r.getNombreProducto();
        }

        public String nombreCarrito(@Nullable String carritoId) {
            if (carritoId == null) return null;
            String nombre = carritos.get(carritoId);
            return nombre != null ? nombre : carritoId;
        }

        /** Nombre actual del usuario; si ya no existe, el guardado en el movimiento o el uid. */
        public String nombreUsuario(RegistroBitacora r) {
            String nombre = r.getUid() != null ? usuarios.get(r.getUid()) : null;
            if (nombre != null) return nombre;
            if (r.getNombreUsuario() != null) return r.getNombreUsuario();
            return r.getUid() != null ? r.getUid() : "";
        }
    }

    public interface CatalogosCallback {
        void onExito(Catalogos catalogos);
        void onError(Exception e);
    }

    public void cargarCatalogos(CatalogosCallback callback) {
        Task<QuerySnapshot> productos = db.collection("inventario_maestro").get(Source.SERVER);
        Task<QuerySnapshot> carritos = db.collection("carritos").get(Source.SERVER);
        Task<QuerySnapshot> usuarios = db.collection("usuarios").get(Source.SERVER);
        Tasks.whenAllSuccess(productos, carritos, usuarios).addOnSuccessListener(r -> {
            Catalogos c = new Catalogos();
            for (DocumentSnapshot d : productos.getResult()) {
                String nombre = d.getString("nombre");
                c.productos.put(d.getId(), nombre != null ? nombre : d.getId());
                if (!Boolean.FALSE.equals(d.getBoolean("activo"))) c.productosActivos.add(d.getId());
                Long stock = d.getLong("stock_almacen");
                c.stockAlmacen.put(d.getId(), stock != null ? stock : 0);
                String destino = d.getString("fusionado_en");
                if (destino != null && !destino.isEmpty()) c.fusionadoEn.put(d.getId(), destino);
            }
            for (DocumentSnapshot d : carritos.getResult()) {
                String nombre = d.getString("nombre");
                c.carritos.put(d.getId(), nombre != null ? nombre : d.getId());
            }
            for (DocumentSnapshot d : usuarios.getResult()) {
                String nombre = d.getString("nombre");
                c.usuarios.put(d.getId(), nombre != null ? nombre : d.getId());
            }
            callback.onExito(c);
        }).addOnFailureListener(callback::onError);
    }

    // ------------------------------------------------------------ lista

    /** Del más reciente al más antiguo; a igual hora, por id. */
    public static final Comparator<RegistroBitacora> RECIENTE_PRIMERO = (a, b) -> {
        Date fa = a.getFecha(), fb = b.getFecha();
        int porFecha = fb == null || fa == null ? Boolean.compare(fa == null, fb == null) : fb.compareTo(fa);
        return porFecha != 0 ? porFecha : b.getId().compareTo(a.getId());
    };

    /** Una consulta en curso: cada {@link #siguiente} trae la página que sigue. */
    public final class Consulta {
        private final MezclaPaginada<RegistroBitacora> mezcla;

        Consulta(FiltroBitacora filtro) {
            List<MezclaPaginada.Fuente<RegistroBitacora>> fuentes = new ArrayList<>();
            for (Query q : consultasPara(filtro)) fuentes.add(new FuenteFirestore(rango(q, filtro)));
            mezcla = new MezclaPaginada<>(fuentes, RECIENTE_PRIMERO, filtro::acepta, tamanoPagina);
        }

        public void siguiente(MezclaPaginada.Respuesta<RegistroBitacora> respuesta) {
            mezcla.siguiente(tamanoPagina, MAX_PEDIDOS_POR_PAGINA, respuesta);
        }

        public boolean hayMas() { return mezcla.hayMas(); }
    }

    public Consulta consultar(FiltroBitacora filtro) {
        return new Consulta(filtro);
    }

    /**
     * Consultas que cubren el filtro. Lo que no se filtra aquí lo descarta FiltroBitacora.acepta.
     * La bitácora de la bodega no tiene producto_id (el producto es el documento padre), así que
     * con producto se lee su subcolección directamente.
     */
    List<Query> consultasPara(FiltroBitacora f) {
        List<Query> consultas = new ArrayList<>();
        if (f.lugar == FiltroBitacora.Lugar.CARRITO) {
            Query q = db.collection("carritos").document(f.carritoId).collection("movimientos");
            if (f.productoId != null) q = q.whereEqualTo("producto_id", f.productoId);
            consultas.add(q);
        } else if (f.lugar == FiltroBitacora.Lugar.BODEGA) {
            if (f.productoId != null) {
                consultas.add(movimientosMaestro(f.productoId));
            } else {
                List<String> tipos = new ArrayList<>(FiltroBitacora.TIPOS_BODEGA);
                if (f.tipo != null) tipos.retainAll(f.tipo.guardados());
                if (tipos.isEmpty()) return consultas;
                // Los de carrito con estos tipos (envíos, retiros, anulaciones) se descartan después
                consultas.add(db.collectionGroup("movimientos").whereIn("tipo", tipos));
            }
        } else if (f.productoId != null) {
            consultas.add(movimientosMaestro(f.productoId));
            consultas.add(db.collectionGroup("movimientos").whereEqualTo("producto_id", f.productoId));
        } else {
            Query q = db.collectionGroup("movimientos");
            if (f.uid != null) q = q.whereEqualTo("uid", f.uid);
            else if (f.tipo != null) q = q.whereIn("tipo", f.tipo.guardados());
            consultas.add(q);
        }
        return consultas;
    }

    private CollectionReference movimientosMaestro(String productoId) {
        return db.collection("inventario_maestro").document(productoId).collection("movimientos");
    }

    private static Query rango(Query q, FiltroBitacora f) {
        q = q.whereGreaterThanOrEqualTo("timestamp", new Timestamp(f.desde));
        if (f.hasta != null) q = q.whereLessThan("timestamp", new Timestamp(f.hasta));
        return q.orderBy("timestamp", Query.Direction.DESCENDING);
    }

    private static final class FuenteFirestore implements MezclaPaginada.Fuente<RegistroBitacora> {
        private final Query base;
        @Nullable private DocumentSnapshot ultimo;

        FuenteFirestore(Query base) { this.base = base; }

        @Override
        public void pedir(int cantidad, Consumer<List<RegistroBitacora>> alRecibir, Consumer<Exception> alFallar) {
            Query q = base.limit(cantidad);
            if (ultimo != null) q = q.startAfter(ultimo);
            q.get(Source.SERVER).addOnSuccessListener(snap -> {
                List<DocumentSnapshot> docs = snap.getDocuments();
                if (!docs.isEmpty()) ultimo = docs.get(docs.size() - 1);
                // Toda subcolección "movimientos" es de la bodega o de un carrito: desde() no da null
                List<RegistroBitacora> lista = new ArrayList<>();
                for (DocumentSnapshot d : docs) {
                    RegistroBitacora r = desde(d);
                    if (r != null) lista.add(r);
                }
                alRecibir.accept(lista);
            }).addOnFailureListener(alFallar::accept);
        }
    }

    /**
     * Movimiento de cualquiera de las dos bitácoras. El lugar y, en la bodega, el producto salen de la
     * ruta del documento. Null si la ruta no es de ninguna de las dos.
     */
    @Nullable
    public static RegistroBitacora desde(DocumentSnapshot d) {
        DocumentReference padre = d.getReference().getParent().getParent();
        if (padre == null) return null;
        String coleccion = padre.getParent().getId();
        String carritoId;
        String productoId;
        if ("inventario_maestro".equals(coleccion)) {
            carritoId = null;
            productoId = padre.getId();
        } else if ("carritos".equals(coleccion)) {
            carritoId = padre.getId();
            productoId = d.getString("producto_id");
        } else {
            return null;
        }
        Timestamp ts = d.getTimestamp("timestamp");
        return new RegistroBitacora(d.getId(), carritoId, productoId != null ? productoId : "",
                d.getString("nombre_producto"), d.getString("tipo"), largo(d.getLong("cantidad")),
                largo(d.getLong("antes")), largo(d.getLong("despues")), d.getString("uid"), d.getString("nombre"),
                d.getString("ref"), ts != null ? ts.toDate() : null, d.getLong("app_version"),
                d.getString("app_version_name"), Boolean.TRUE.equals(d.getBoolean("al_almacen")), d.getString("producto_origen"),
                d.getString("carrito_id"));
    }

    private static long largo(@Nullable Long v) { return v != null ? v : 0; }

    // ------------------------------------------------------------ detalle

    public interface ContraparteCallback {
        /** Null si no existe (movimientos anteriores a la v2, cuando la bodega no llevaba bitácora). */
        void onResultado(@Nullable RegistroBitacora contraparte);
        void onError(Exception e);
    }

    /** El movimiento gemelo de un envío, retiro o anulación al almacén: mismo id, en el otro lado. */
    public void contraparte(RegistroBitacora r, ContraparteCallback callback) {
        DocumentReference ref;
        if (!r.tieneContraparte()) {
            callback.onResultado(null);
            return;
        }
        if (r.esBodega()) {
            String carrito = r.carritoDeLaContraparte();
            if (carrito == null) {
                callback.onResultado(null);
                return;
            }
            ref = db.collection("carritos").document(carrito).collection("movimientos").document(r.getId());
        } else {
            ref = movimientosMaestro(r.getProductoId()).document(r.getId());
        }
        ref.get(Source.SERVER)
                .addOnSuccessListener(d -> callback.onResultado(d.exists() ? desde(d) : null))
                .addOnFailureListener(callback::onError);
    }

    // ------------------------------------------------------------ verificar

    public interface VerificacionCallback {
        /** paso: "carrito" o "bodega"; nombre: carrito o producto en revisión. */
        void onAvance(String paso, @Nullable String nombre, int hechos, int total);
        void onTerminado(List<VerificadorBitacora.Hallazgo> hallazgos, int lugaresRevisados);
        void onError(Exception e);
    }

    /**
     * Revisa cada carrito y la bodega de cada producto activo. Las lecturas y el cálculo corren fuera
     * del hilo principal; los avisos llegan por {@code entrega}.
     */
    public void verificar(Executor entrega, VerificacionCallback callback) {
        ExecutorService trabajo = Executors.newSingleThreadExecutor();
        cargarCatalogos(new CatalogosCallback() {
            @Override public void onExito(Catalogos c) {
                trabajo.execute(() -> {
                    try {
                        List<VerificadorBitacora.Hallazgo> hallazgos = new ArrayList<>();
                        List<String> carritos = new ArrayList<>(c.carritos.keySet());
                        List<String> productos = new ArrayList<>(c.productosActivos);
                        Collections.sort(productos);
                        int total = carritos.size() + productos.size();
                        int hechos = 0;
                        for (String carritoId : carritos) {
                            int n = hechos;
                            entrega.execute(() -> callback.onAvance("carrito", c.nombreCarrito(carritoId), n, total));
                            hallazgos.addAll(revisarCarrito(carritoId));
                            hechos++;
                        }
                        for (int i = 0; i < productos.size(); i += PRODUCTOS_EN_PARALELO) {
                            List<String> lote = productos.subList(i, Math.min(productos.size(), i + PRODUCTOS_EN_PARALELO));
                            int n = hechos;
                            String nombre = c.productos.get(lote.get(0));
                            entrega.execute(() -> callback.onAvance("bodega", nombre, n, total));
                            List<Task<List<RegistroBitacora>>> lecturas = new ArrayList<>();
                            for (String sku : lote) lecturas.add(leerTodo(movimientosMaestro(sku)));
                            Tasks.await(Tasks.whenAll(lecturas));
                            for (int j = 0; j < lote.size(); j++) {
                                String sku = lote.get(j);
                                Long stock = c.stockAlmacen.get(sku);
                                hallazgos.addAll(VerificadorBitacora.revisarBodega(sku, lecturas.get(j).getResult(),
                                        stock != null ? stock : 0));
                            }
                            hechos += lote.size();
                        }
                        int revisados = total;
                        entrega.execute(() -> callback.onTerminado(hallazgos, revisados));
                    } catch (Exception e) {
                        entrega.execute(() -> callback.onError(e));
                    } finally {
                        trabajo.shutdown();
                    }
                });
            }

            @Override public void onError(Exception e) {
                trabajo.shutdown();
                entrega.execute(() -> callback.onError(e));
            }
        });
    }

    /**
     * Como {@link #verificar}, pero solo la cadena de un producto: su bodega y cada carrito. En un
     * carrito lee sus movimientos y las fusiones en las que fue el duplicado (producto_origen), que lo
     * dejan en 0. Son pocas lecturas: sirve para investigar un reclamo concreto.
     */
    public void verificarProducto(String productoId, Executor entrega, VerificacionCallback callback) {
        ExecutorService trabajo = Executors.newSingleThreadExecutor();
        trabajo.execute(() -> {
            try {
                Task<QuerySnapshot> carritos = db.collection("carritos").get(Source.SERVER);
                Task<DocumentSnapshot> maestro = db.collection("inventario_maestro").document(productoId).get(Source.SERVER);
                List<RegistroBitacora> bodega = Tasks.await(leerTodo(movimientosMaestro(productoId)));
                Long stock = Tasks.await(maestro).getLong("stock_almacen");
                List<VerificadorBitacora.Hallazgo> hallazgos = new ArrayList<>(
                        VerificadorBitacora.revisarBodega(productoId, bodega, stock != null ? stock : 0));
                List<DocumentSnapshot> listaCarritos = Tasks.await(carritos).getDocuments();
                int total = listaCarritos.size() + 1;
                for (int i = 0; i < listaCarritos.size(); i++) {
                    DocumentSnapshot carrito = listaCarritos.get(i);
                    String nombre = carrito.getString("nombre");
                    int hechos = i + 1;
                    entrega.execute(() -> callback.onAvance("carrito", nombre != null ? nombre : carrito.getId(), hechos, total));
                    hallazgos.addAll(revisarProductoEnCarrito(carrito.getId(), productoId));
                }
                entrega.execute(() -> callback.onTerminado(hallazgos, total));
            } catch (Exception e) {
                entrega.execute(() -> callback.onError(e));
            } finally {
                trabajo.shutdown();
            }
        });
    }

    /** Corre en el hilo de trabajo. Solo los hallazgos del producto pedido. */
    private List<VerificadorBitacora.Hallazgo> revisarProductoEnCarrito(String carritoId, String productoId) throws Exception {
        CollectionReference movimientos = db.collection("carritos").document(carritoId).collection("movimientos");
        Task<QuerySnapshot> propios = movimientos.whereEqualTo("producto_id", productoId).get(Source.SERVER);
        Task<QuerySnapshot> comoDuplicado = movimientos.whereEqualTo("producto_origen", productoId).get(Source.SERVER);
        Task<DocumentSnapshot> stock = db.collection("carritos").document(carritoId)
                .collection("stock").document(productoId).get(Source.SERVER);
        Map<String, RegistroBitacora> porId = new LinkedHashMap<>();
        for (DocumentSnapshot d : Tasks.await(propios)) agregar(porId, d);
        for (DocumentSnapshot d : Tasks.await(comoDuplicado)) agregar(porId, d);
        Map<String, Long> actual = new HashMap<>();
        DocumentSnapshot doc = Tasks.await(stock);
        if (doc.exists()) {
            Long cantidad = doc.getLong("cantidad_disponible");
            actual.put(productoId, cantidad != null ? cantidad : 0);
        }
        List<VerificadorBitacora.Hallazgo> soloEste = new ArrayList<>();
        for (VerificadorBitacora.Hallazgo h
                : VerificadorBitacora.revisarCarrito(carritoId, new ArrayList<>(porId.values()), actual)) {
            // Una fusión también arrastra la cadena del que se quedó: esa no se revisó completa
            if (productoId.equals(h.productoId)) soloEste.add(h);
        }
        return soloEste;
    }

    private static void agregar(Map<String, RegistroBitacora> porId, DocumentSnapshot d) {
        RegistroBitacora r = desde(d);
        if (r != null) porId.put(r.getId(), r);
    }

    /** Corre en el hilo de trabajo (usa Tasks.await). */
    private List<VerificadorBitacora.Hallazgo> revisarCarrito(String carritoId) throws Exception {
        DocumentReference carrito = db.collection("carritos").document(carritoId);
        Task<QuerySnapshot> stock = carrito.collection("stock").get(Source.SERVER);
        List<RegistroBitacora> movimientos = Tasks.await(leerTodo(carrito.collection("movimientos")));
        Map<String, Long> actual = new HashMap<>();
        for (DocumentSnapshot d : Tasks.await(stock)) {
            Long cantidad = d.getLong("cantidad_disponible");
            actual.put(d.getId(), cantidad != null ? cantidad : 0);
        }
        return VerificadorBitacora.revisarCarrito(carritoId, movimientos, actual);
    }

    /**
     * Toda la colección, en orden de fecha, de a {@value #LOTE_LECTURA}. Las respuestas se procesan en
     * el hilo de Firestore, no en el de trabajo: ese espera con Tasks.await.
     */
    Task<List<RegistroBitacora>> leerTodo(CollectionReference coleccion) {
        Executor executor = Runnable::run;
        com.google.android.gms.tasks.TaskCompletionSource<List<RegistroBitacora>> fin =
                new com.google.android.gms.tasks.TaskCompletionSource<>();
        leerDesde(coleccion.orderBy("timestamp", Query.Direction.ASCENDING), null, new ArrayList<>(), executor, fin);
        return fin.getTask();
    }

    private void leerDesde(Query base, @Nullable DocumentSnapshot desde, List<RegistroBitacora> acumulado,
                           Executor executor,
                           com.google.android.gms.tasks.TaskCompletionSource<List<RegistroBitacora>> fin) {
        Query q = base.limit(LOTE_LECTURA);
        if (desde != null) q = q.startAfter(desde);
        q.get(Source.SERVER).addOnSuccessListener(executor, snap -> {
            List<DocumentSnapshot> docs = snap.getDocuments();
            for (DocumentSnapshot d : docs) {
                RegistroBitacora r = desde(d);
                if (r != null) acumulado.add(r);
            }
            if (docs.size() < LOTE_LECTURA) fin.setResult(acumulado);
            else leerDesde(base, docs.get(docs.size() - 1), acumulado, executor, fin);
        }).addOnFailureListener(executor, fin::setException);
    }
}
