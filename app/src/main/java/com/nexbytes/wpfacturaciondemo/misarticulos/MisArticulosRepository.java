package com.nexbytes.wpfacturaciondemo.misarticulos;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.AggregateField;
import com.google.firebase.firestore.AggregateQuerySnapshot;
import com.google.firebase.firestore.AggregateSource;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.Source;
import com.nexbytes.wpfacturaciondemo.SessionManager;
import com.nexbytes.wpfacturaciondemo.WPApplication;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * "Mis artículos" del vendedor. Hoy, un día o un Mes: items de las ventas propias, sin las anuladas
 * y con los productos fusionados unidos al que se quedó; los días cerrados salen de la caché local.
 * Año: solo totales por mes, con consultas de agregación; los meses cerrados salen de la caché.
 */
public class MisArticulosRepository {

    public static final ZoneId ZONA = ZoneId.of("America/El_Salvador");
    /** Por consulta de items. Si se llega, el resultado puede estar incompleto y no se guarda. */
    private static final int LIMITE_ITEMS = 5000;

    /** Productos fusionados (sku -> fusionado_en): cambian poco, se guardan en memoria un rato. */
    private static final long VIGENCIA_FUSIONES_MS = 5 * 60 * 1000;
    private static Map<String, String> fusionesEnMemoria;
    private static long fusionesLeidasEn;

    /** Lecturas y escrituras de la caché, fuera del hilo principal. */
    private static final ExecutorService DISCO = Executors.newSingleThreadExecutor();

    private final Context appContext;
    private final Handler principal = new Handler(Looper.getMainLooper());

    public MisArticulosRepository(Context context) {
        this.appContext = context.getApplicationContext();
    }

    private FirebaseFirestore getDb() {
        if (WPApplication.getInstance() != null) {
            WPApplication.getInstance().inicializarFirebase();
        }
        return FirebaseFirestore.getInstance();
    }

    public interface PeriodoCallback {
        /** @param completo false si alguna consulta llegó al límite: los números pueden quedar cortos */
        void onExito(ResumenArticulos.Periodo periodo, boolean completo);
        void onError(Exception e);
    }

    public interface AnioCallback {
        void onExito(ResumenAnio.Totales totales);
        void onError(Exception e);
    }

    // ------------------------------------------------------------------ Hoy, un día o un mes

    /** Período [desde, hasta) en días de El Salvador. Para Hoy: desde = hoy, hasta = mañana. */
    public void cargarPeriodo(LocalDate desde, LocalDate hasta, PeriodoCallback callback) {
        String uid = SessionManager.getInstance().getUid();
        if (uid == null) {
            callback.onError(new IllegalStateException("Sin sesión"));
            return;
        }
        LocalDate hoy = LocalDate.now(ZONA);
        List<LocalDate> dias = PlanConsulta.dias(desde, hasta, hoy);
        CacheMisArticulos cache = new CacheMisArticulos(appContext, uid);

        DISCO.execute(() -> {
            CacheMisArticulos.Datos guardado = cache.leer();
            principal.post(() -> consultarPeriodo(uid, hoy, dias, guardado, cache, callback));
        });
    }

    private void consultarPeriodo(String uid, LocalDate hoy, List<LocalDate> dias,
                                  CacheMisArticulos.Datos guardado, CacheMisArticulos cache,
                                  PeriodoCallback callback) {
        FirebaseFirestore db = getDb();
        List<PlanConsulta.Rango> rangos = PlanConsulta.rangosAConsultar(dias, hoy, guardado.dias.keySet());

        // Días que salen de la caché (los que no entran en ningún rango a consultar)
        Set<String> aConsultar = new HashSet<>();
        for (PlanConsulta.Rango r : rangos) aConsultar.addAll(r.getFechas());
        List<ResumenArticulos.Dia> desdeCache = new ArrayList<>();
        for (LocalDate d : dias) {
            if (!aConsultar.contains(d.toString())) desdeCache.add(guardado.dias.get(d.toString()));
        }

        // Productos fusionados: se unen al que se quedó al combinar (inventario_maestro es legible)
        Task<Map<String, String>> tFusionados = fusiones(db);

        List<Task<QuerySnapshot>> tItems = new ArrayList<>();
        for (PlanConsulta.Rango r : rangos) {
            tItems.add(db.collectionGroup("items")
                    .whereEqualTo("vendedor_id", uid)
                    .whereGreaterThanOrEqualTo("fecha", r.getDesde().toString())
                    .whereLessThan("fecha", r.getHasta().toString())
                    .limit(LIMITE_ITEMS)
                    .get(Source.SERVER));
        }
        // Ventas anuladas del vendedor en esos días. Por timestamp, con un día de margen a cada lado:
        // sobran tickets en el conjunto, pero no importa, solo se usan para descartar sus items.
        Task<QuerySnapshot> tAnuladas = rangos.isEmpty() ? Tasks.forResult(null)
                : db.collection("ventas")
                        .whereEqualTo("vendedor_id", uid)
                        .whereEqualTo("anulada", true)
                        .whereGreaterThanOrEqualTo("timestamp", inicioDe(rangos.get(0).getDesde().minusDays(1)))
                        .whereLessThan("timestamp", inicioDe(rangos.get(rangos.size() - 1).getHasta().plusDays(1)))
                        .get(Source.SERVER);

        List<Task<?>> todas = new ArrayList<>(tItems);
        todas.add(tAnuladas);
        todas.add(tFusionados);

        Tasks.whenAllComplete(todas).addOnSuccessListener(ignorado -> {
            for (Task<QuerySnapshot> t : tItems) {
                if (!t.isSuccessful()) {
                    callback.onError(t.getException());
                    return;
                }
            }
            if (!tAnuladas.isSuccessful()) {
                callback.onError(tAnuladas.getException());
                return;
            }

            Set<String> anuladas = new HashSet<>();
            if (tAnuladas.getResult() != null) {
                for (DocumentSnapshot v : tAnuladas.getResult().getDocuments()) anuladas.add(v.getId());
            }
            // Sin la lista de fusionados se muestra igual, sin unificarlos
            Map<String, String> fusionadoEn = tFusionados.isSuccessful() ? tFusionados.getResult() : new HashMap<>();

            boolean completo = true;
            Map<String, ResumenArticulos.Dia> nuevos = new HashMap<>();
            for (int i = 0; i < rangos.size(); i++) {
                QuerySnapshot snapshot = tItems.get(i).getResult();
                if (snapshot.size() >= LIMITE_ITEMS) completo = false;
                List<ResumenArticulos.Item> items = new ArrayList<>();
                for (DocumentSnapshot doc : snapshot.getDocuments()) items.add(itemDesde(doc));
                nuevos.putAll(ResumenArticulos.porDia(rangos.get(i).getFechas(), items, anuladas));
            }

            // Guardar los días cerrados (hoy nunca); un resultado incompleto no se guarda
            if (completo) {
                Map<String, ResumenArticulos.Dia> cerrados = new HashMap<>();
                for (ResumenArticulos.Dia d : nuevos.values()) {
                    if (PlanConsulta.diaCerrado(LocalDate.parse(d.getFecha()), hoy)) cerrados.put(d.getFecha(), d);
                }
                DISCO.execute(() -> cache.guardar(cerrados, new HashMap<>()));
            }

            List<ResumenArticulos.Dia> todos = new ArrayList<>(desdeCache);
            todos.addAll(nuevos.values());
            callback.onExito(ResumenArticulos.combinar(todos, fusionadoEn::get), completo);
        });
    }

    /**
     * sku -> fusionado_en de los productos dados de baja. Se lee una vez y se reutiliza unos
     * minutos (entre Hoy, Mes y los cambios de fecha), para no pagar esas lecturas en cada apertura.
     */
    private static Task<Map<String, String>> fusiones(FirebaseFirestore db) {
        synchronized (MisArticulosRepository.class) {
            if (fusionesEnMemoria != null && System.currentTimeMillis() - fusionesLeidasEn < VIGENCIA_FUSIONES_MS) {
                return Tasks.forResult(fusionesEnMemoria);
            }
        }
        return db.collection("inventario_maestro").whereEqualTo("activo", false).get()
                .continueWith(t -> {
                    Map<String, String> mapa = new HashMap<>();
                    for (DocumentSnapshot p : t.getResult().getDocuments()) {
                        if (p.getString("fusionado_en") != null) mapa.put(p.getId(), p.getString("fusionado_en"));
                    }
                    synchronized (MisArticulosRepository.class) {
                        fusionesEnMemoria = mapa;
                        fusionesLeidasEn = System.currentTimeMillis();
                    }
                    return mapa;
                });
    }

    private static ResumenArticulos.Item itemDesde(DocumentSnapshot doc) {
        String ticketId = doc.getString("ticket_id");
        if (ticketId == null) {
            DocumentReference venta = doc.getReference().getParent().getParent();
            ticketId = venta != null ? venta.getId() : null;
        }
        Long cantidad = doc.getLong("cantidad");
        return new ResumenArticulos.Item(ticketId, doc.getString("producto_id"), doc.getString("nombre_producto"),
                doc.getString("fecha"), cantidad != null ? cantidad : 0,
                num(doc.get("subtotal")), num(doc.get("ganancia_vendedor")));
    }

    // ------------------------------------------------------------------ Corte de artículos del día

    public interface CorteCallback {
        void onExito(CorteArticulos.Corte corte);
        /** El vendedor no tiene carrito asignado: no hay corte que mostrar. */
        void onSinCarrito();
        void onError(Exception e);
    }

    /**
     * Corte de artículos de un día en el carrito actual del vendedor: movimientos de ese día y, si
     * es hoy, el stock actual. Si el día tiene ventas pero ningún movimiento (antes de la versión
     * con historial), solo lo vendido (de las ventas del vendedor) y lo que queda.
     *
     * @param vendidosDelDia productos vendidos por el vendedor ese día (de cargarPeriodo)
     */
    public void cargarCorte(LocalDate dia, List<ResumenArticulos.Producto> vendidosDelDia, CorteCallback callback) {
        String uid = SessionManager.getInstance().getUid();
        String carritoId = SessionManager.getInstance().getCarritoActivoId();
        if (carritoId == null || carritoId.isEmpty()) {
            callback.onSinCarrito();
            return;
        }
        boolean esHoy = dia.equals(LocalDate.now(ZONA));
        FirebaseFirestore db = getDb();
        DocumentReference carrito = db.collection("carritos").document(carritoId);

        Task<QuerySnapshot> tMovimientos = carrito.collection("movimientos")
                .whereGreaterThanOrEqualTo("timestamp", inicioDe(dia))
                .whereLessThan("timestamp", inicioDe(dia.plusDays(1)))
                .orderBy("timestamp", com.google.firebase.firestore.Query.Direction.ASCENDING)
                .get(Source.SERVER);
        Task<QuerySnapshot> tStock = esHoy ? carrito.collection("stock").get(Source.SERVER) : Tasks.forResult(null);

        Tasks.whenAllSuccess(tMovimientos, tStock).addOnSuccessListener(ignorado -> {
            Map<String, CorteArticulos.Stock> stock = null;
            if (esHoy) {
                stock = new HashMap<>();
                for (DocumentSnapshot s : tStock.getResult().getDocuments()) {
                    Long cd = s.getLong("cantidad_disponible");
                    stock.put(s.getId(), new CorteArticulos.Stock(s.getString("nombre_producto"), cd != null ? cd : 0));
                }
            }

            List<CorteArticulos.Movimiento> movimientos = new ArrayList<>();
            for (DocumentSnapshot m : tMovimientos.getResult().getDocuments()) {
                movimientos.add(new CorteArticulos.Movimiento(m.getString("tipo"), m.getString("producto_id"),
                        m.getString("nombre_producto"), largo(m.get("cantidad")), largo(m.get("antes")),
                        largo(m.get("despues")), m.getString("uid"), Boolean.TRUE.equals(m.getBoolean("al_almacen")),
                        m.getString("producto_origen"), m.getString("nombre_origen")));
            }

            if (movimientos.isEmpty() && !vendidosDelDia.isEmpty()) {
                callback.onExito(CorteArticulos.sinMovimientos(vendidosDelDia, stock));
            } else {
                callback.onExito(CorteArticulos.calcular(movimientos, stock, uid));
            }
        }).addOnFailureListener(callback::onError);
    }

    public interface NombreCallback {
        void listo(String nombre);
    }

    /**
     * Nombre del carrito activo para el corte impreso: el de la sesión si ya se leyó; si no, una
     * lectura de carritos/{id} que queda guardada en la sesión. Si falla, devuelve el código.
     */
    public void nombreCarritoActivo(NombreCallback callback) {
        SessionManager sesion = SessionManager.getInstance();
        String carritoId = sesion.getCarritoActivoId();
        String guardado = sesion.getNombreCarritoActivo();
        if (carritoId == null || guardado != null) {
            callback.listo(guardado != null ? guardado : "");
            return;
        }
        getDb().collection("carritos").document(carritoId).get()
                .addOnSuccessListener(doc -> {
                    String nombre = doc.getString("nombre");
                    if (nombre == null || nombre.trim().isEmpty()) {
                        callback.listo(carritoId);
                        return;
                    }
                    sesion.setNombreCarrito(carritoId, nombre);
                    callback.listo(nombre);
                })
                .addOnFailureListener(e -> callback.listo(carritoId));
    }

    // ------------------------------------------------------------------ Año

    /** Totales por mes del año; sin lista de productos ni descarga de items. */
    public void cargarAnio(int anio, AnioCallback callback) {
        String uid = SessionManager.getInstance().getUid();
        if (uid == null) {
            callback.onError(new IllegalStateException("Sin sesión"));
            return;
        }
        YearMonth actual = YearMonth.now(ZONA);
        List<YearMonth> meses = PlanConsulta.meses(anio, actual);
        CacheMisArticulos cache = new CacheMisArticulos(appContext, uid);

        DISCO.execute(() -> {
            CacheMisArticulos.Datos guardado = cache.leer();
            principal.post(() -> consultarAnio(uid, actual, meses, guardado, cache, callback));
        });
    }

    private void consultarAnio(String uid, YearMonth actual, List<YearMonth> meses,
                               CacheMisArticulos.Datos guardado, CacheMisArticulos cache, AnioCallback callback) {
        FirebaseFirestore db = getDb();
        List<YearMonth> faltan = PlanConsulta.mesesAConsultar(meses, actual, guardado.meses.keySet());

        List<ResumenAnio.Mes> resultado = new ArrayList<>();
        for (YearMonth m : meses) {
            if (!faltan.contains(m)) resultado.add(guardado.meses.get(m.toString()));
        }

        List<Task<ResumenAnio.Mes>> tareas = new ArrayList<>();
        for (YearMonth m : faltan) tareas.add(consultarMes(db, uid, m));

        Tasks.whenAllComplete(tareas).addOnSuccessListener(ignorado -> {
            Map<String, ResumenAnio.Mes> cerrados = new HashMap<>();
            for (Task<ResumenAnio.Mes> t : tareas) {
                if (!t.isSuccessful()) {
                    callback.onError(t.getException());
                    return;
                }
                ResumenAnio.Mes mes = t.getResult();
                resultado.add(mes);
                if (PlanConsulta.mesCerrado(YearMonth.parse(mes.getClave()), actual)) cerrados.put(mes.getClave(), mes);
            }
            DISCO.execute(() -> cache.guardar(new HashMap<>(), cerrados));
            callback.onExito(ResumenAnio.totales(resultado));
        });
    }

    /**
     * Un mes con agregaciones del servidor (no descarga documentos de ventas ni de items):
     * count y sum de las ventas no anuladas, sum(cantidad) de todos los items, y la cantidad de los
     * items de las ventas anuladas (pocas: se listan y se suma cada una).
     */
    private Task<ResumenAnio.Mes> consultarMes(FirebaseFirestore db, String uid, YearMonth mes) {
        Timestamp inicio = inicioDe(mes.atDay(1));
        Timestamp fin = inicioDe(mes.plusMonths(1).atDay(1));

        AggregateField.SumAggregateField sumaTotal = AggregateField.sum("total_ticket");
        AggregateField.SumAggregateField sumaGanancia = AggregateField.sum("ganancia_vendedor_total");
        Task<AggregateQuerySnapshot> tVentas = db.collection("ventas")
                .whereEqualTo("vendedor_id", uid)
                .whereEqualTo("anulada", false)
                .whereGreaterThanOrEqualTo("timestamp", inicio)
                .whereLessThan("timestamp", fin)
                .aggregate(AggregateField.count(), sumaTotal, sumaGanancia)
                .get(AggregateSource.SERVER);

        AggregateField.SumAggregateField sumaCantidad = AggregateField.sum("cantidad");
        Task<AggregateQuerySnapshot> tItems = db.collectionGroup("items")
                .whereEqualTo("vendedor_id", uid)
                .whereGreaterThanOrEqualTo("fecha", mes.atDay(1).toString())
                .whereLessThan("fecha", mes.plusMonths(1).atDay(1).toString())
                .aggregate(sumaCantidad)
                .get(AggregateSource.SERVER);

        Task<Long> tAnuladas = db.collection("ventas")
                .whereEqualTo("vendedor_id", uid)
                .whereEqualTo("anulada", true)
                .whereGreaterThanOrEqualTo("timestamp", inicio)
                .whereLessThan("timestamp", fin)
                .get(Source.SERVER)
                .continueWithTask(t -> {
                    List<Task<AggregateQuerySnapshot>> sumas = new ArrayList<>();
                    for (DocumentSnapshot venta : t.getResult().getDocuments()) {
                        sumas.add(venta.getReference().collection("items")
                                .aggregate(sumaCantidad).get(AggregateSource.SERVER));
                    }
                    return Tasks.whenAllSuccess(sumas).continueWith(t2 -> {
                        long total = 0;
                        for (Task<AggregateQuerySnapshot> s : sumas) total += largo(s.getResult().get(sumaCantidad));
                        return total;
                    });
                });

        return Tasks.whenAllSuccess(tVentas, tItems, tAnuladas).continueWith(t -> {
            AggregateQuerySnapshot ventas = tVentas.getResult();
            return ResumenAnio.mes(mes.toString(), ventas.getCount(),
                    decimal(ventas.get(sumaTotal)), decimal(ventas.get(sumaGanancia)),
                    largo(tItems.getResult().get(sumaCantidad)), tAnuladas.getResult());
        });
    }

    // ------------------------------------------------------------------ ayudas

    private static Timestamp inicioDe(LocalDate dia) {
        return new Timestamp(Date.from(dia.atStartOfDay(ZONA).toInstant()));
    }

    private static double num(Object o) { return o instanceof Number ? ((Number) o).doubleValue() : 0; }
    private static double decimal(Object o) { return num(o); }
    private static long largo(Object o) { return o instanceof Number ? ((Number) o).longValue() : 0; }
}
