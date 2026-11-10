package com.nexbytes.wpfacturaciondemo.inventario;

import androidx.annotation.Nullable;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.TaskCompletionSource;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.Source;
import com.nexbytes.wpfacturaciondemo.WPApplication;
import com.nexbytes.wpfacturaciondemo.util.FechaUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Datos del cuadre de inventario (CuadreInventario) de un carrito o de la bodega. Solo lee.
 *
 * Carrito: las ventas salen de ventas + ventas/{id}/items del carrito (existen con cualquier
 * versión); envíos, retiros, anulaciones y fusiones, de carritos/{c}/movimientos, leído por ruta.
 * Una anulación sin movimiento (versiones anteriores a la v2) se toma de ventas.anulada_en.
 * Bodega: inventario_maestro/{id}/movimientos de cada producto.
 */
public class CuadreRepository {

    private static final int LOTE = 500;
    private static final int PRODUCTOS_EN_PARALELO = 8;
    private static final long UN_DIA_MS = 24L * 60 * 60 * 1000;

    private final FirebaseFirestore db;
    private final BitacoraRepository bitacora;

    public CuadreRepository() {
        this(firestorePorDefecto());
    }

    public CuadreRepository(FirebaseFirestore db) {
        this.db = db;
        this.bitacora = new BitacoraRepository(db, BitacoraRepository.PAGINA);
    }

    private static FirebaseFirestore firestorePorDefecto() {
        if (WPApplication.getInstance() != null) WPApplication.getInstance().inicializarFirebase();
        return FirebaseFirestore.getInstance();
    }

    /** Cuadre listo, con los nombres para mostrarlo. */
    public static final class Resultado {
        /** Null: la bodega. */
        @Nullable public final String carritoId;
        public final Date desde;
        @Nullable public final Date hasta;
        public final List<CuadreInventario.Fila> filas;
        public final BitacoraRepository.Catalogos catalogos;
        /** Ventas del rango sin movimiento VENTA (hechas con una versión antigua); 0 en la bodega. */
        public final int ventasSinMovimiento;

        Resultado(@Nullable String carritoId, Date desde, @Nullable Date hasta, List<CuadreInventario.Fila> filas,
                  BitacoraRepository.Catalogos catalogos, int ventasSinMovimiento) {
            this.carritoId = carritoId;
            this.desde = desde;
            this.hasta = hasta;
            this.filas = filas;
            this.catalogos = catalogos;
            this.ventasSinMovimiento = ventasSinMovimiento;
        }

        public int conDiferencia() {
            int n = 0;
            for (CuadreInventario.Fila f : filas) if (f.tieneDiferencia()) n++;
            return n;
        }

        public int cuadran() {
            int n = 0;
            for (CuadreInventario.Fila f : filas) if (f.tieneReferencia() && !f.tieneDiferencia()) n++;
            return n;
        }

        public int sinReferencia() {
            int n = 0;
            for (CuadreInventario.Fila f : filas) if (!f.tieneReferencia()) n++;
            return n;
        }
    }

    public interface Callback {
        void onAvance(String paso);
        void onTerminado(Resultado resultado);
        void onError(Exception e);
    }

    /** {@code carritoId} null: la bodega. Las lecturas corren fuera del hilo principal. */
    public void cuadrar(@Nullable String carritoId, Date desde, @Nullable Date hasta, Executor entrega, Callback callback) {
        ExecutorService trabajo = Executors.newSingleThreadExecutor();
        trabajo.execute(() -> {
            try {
                BitacoraRepository.Catalogos c = Tasks.await(catalogos());
                List<CuadreInventario.Evento> eventos = new ArrayList<>();
                List<CuadreInventario.Observacion> observaciones = new ArrayList<>();
                Map<String, Long> stock = new HashMap<>();
                int sinMovimiento = 0;
                if (carritoId != null) {
                    entrega.execute(() -> callback.onAvance("movimientos"));
                    sinMovimiento = leerCarrito(carritoId, desde, hasta, c, eventos, observaciones, stock, entrega, callback);
                } else {
                    leerBodega(c, eventos, observaciones, stock, entrega, callback);
                }
                List<CuadreInventario.Fila> filas = CuadreInventario.calcular(desde, hasta, eventos, observaciones,
                        stock, c.fusionadoEn::get);
                Resultado r = new Resultado(carritoId, desde, hasta, filas, c, sinMovimiento);
                entrega.execute(() -> callback.onTerminado(r));
            } catch (Exception e) {
                entrega.execute(() -> callback.onError(e));
            } finally {
                trabajo.shutdown();
            }
        });
    }

    private Task<BitacoraRepository.Catalogos> catalogos() {
        TaskCompletionSource<BitacoraRepository.Catalogos> fin = new TaskCompletionSource<>();
        bitacora.cargarCatalogos(new BitacoraRepository.CatalogosCallback() {
            @Override public void onExito(BitacoraRepository.Catalogos c) { fin.setResult(c); }
            @Override public void onError(Exception e) { fin.setException(e); }
        });
        return fin.getTask();
    }

    // ---------------------------------------------------------------- carrito

    /** Devuelve cuántas ventas del rango no tienen movimiento VENTA. */
    private int leerCarrito(String carritoId, Date desde, @Nullable Date hasta, BitacoraRepository.Catalogos c,
                             List<CuadreInventario.Evento> eventos, List<CuadreInventario.Observacion> observaciones,
                             Map<String, Long> stock, Executor entrega, Callback callback) throws Exception {
        DocumentReference carrito = db.collection("carritos").document(carritoId);
        Task<QuerySnapshot> docsStock = carrito.collection("stock").get(Source.SERVER);
        List<RegistroBitacora> movimientos = Tasks.await(bitacora.leerTodo(carrito.collection("movimientos")));
        for (DocumentSnapshot d : Tasks.await(docsStock)) {
            Long q = d.getLong("cantidad_disponible");
            stock.put(d.getId(), q != null ? q : 0);
        }

        // Anulaciones con movimiento: la devolución sale del movimiento (o no hay, si fue a la bodega)
        Set<String> anulacionesConMovimiento = new HashSet<>();
        Set<String> ventasConMovimiento = new HashSet<>();
        Map<String, Date> ultimaAnteriorPorProducto = new HashMap<>();
        for (RegistroBitacora m : movimientos) {
            if (m.getFecha() == null) continue;
            String quien = c.nombreUsuario(m);
            String tipo = m.getTipo();
            if (MovimientoStock.ANULACION.equals(tipo) && m.getRef() != null) anulacionesConMovimiento.add(m.getRef());
            if (MovimientoStock.VENTA.equals(tipo) && m.getRef() != null) ventasConMovimiento.add(m.getRef());
            if (m.isAlAlmacen()) continue; // sus números son de la bodega
            observaciones.add(new CuadreInventario.Observacion(m.getProductoId(), m.getFecha(), m.getAntes(),
                    m.getDespues(), MovimientoStock.FUSION.equals(tipo)));
            if (m.getFecha().before(desde)) {
                Date previa = ultimaAnteriorPorProducto.get(m.getProductoId());
                if (previa == null || m.getFecha().after(previa)) ultimaAnteriorPorProducto.put(m.getProductoId(), m.getFecha());
            }
            long v = m.variacion();
            switch (tipo) {
                case MovimientoStock.ENVIO:
                    eventos.add(evento(m, v, CuadreInventario.Clase.RECIBIDO, null, quien));
                    break;
                case MovimientoStock.RETIRO:
                    eventos.add(evento(m, v, CuadreInventario.Clase.RETIRADO, null, quien));
                    break;
                case MovimientoStock.ANULACION:
                    eventos.add(evento(m, v, CuadreInventario.Clase.ANULACION, m.getRef(), quien));
                    break;
                case MovimientoStock.FUSION:
                    eventos.add(evento(m, v, CuadreInventario.Clase.FUSION, null, quien));
                    if (m.getOrigenId() != null) {
                        eventos.add(new CuadreInventario.Evento(m.getOrigenId(), m.getFecha(), -m.getCantidad(),
                                CuadreInventario.Clase.FUSION, null, quien, tipo, false));
                    }
                    break;
                default:
                    break; // VENTA: las ventas salen de items
            }
        }

        // Ventas desde la observación anterior más vieja que se use (o desde el inicio del rango)
        Date inicioLectura = desde;
        for (Date d : ultimaAnteriorPorProducto.values()) if (d.before(inicioLectura)) inicioLectura = d;
        entrega.execute(() -> callback.onAvance("ventas"));
        Map<String, DocumentSnapshot> ventas = new HashMap<>();
        for (DocumentSnapshot v : leer(db.collection("ventas").whereEqualTo("carrito_id", carritoId)
                .whereGreaterThanOrEqualTo("timestamp", new Timestamp(inicioLectura))
                .orderBy("timestamp", Query.Direction.ASCENDING))) {
            ventas.put(v.getId(), v);
        }
        String fechaItems = FechaUtils.fechaISO(new Date(inicioLectura.getTime() - UN_DIA_MS));
        List<DocumentSnapshot> items = leer(db.collectionGroup("items").whereEqualTo("carrito_id", carritoId)
                .whereGreaterThanOrEqualTo("fecha", fechaItems)
                .orderBy("fecha", Query.Direction.ASCENDING));
        for (DocumentSnapshot item : items) {
            DocumentSnapshot venta = ventas.get(item.getString("ticket_id"));
            if (venta == null) continue;
            Timestamp ts = venta.getTimestamp("timestamp");
            Long q = item.getLong("cantidad");
            String sku = item.getString("producto_id");
            if (ts == null || q == null || sku == null) continue;
            boolean anulada = Boolean.TRUE.equals(venta.getBoolean("anulada"));
            String vendedor = venta.getString("vendedor_nombre");
            eventos.add(new CuadreInventario.Evento(sku, ts.toDate(), -q, CuadreInventario.Clase.VENTA, venta.getId(),
                    vendedor, null, anulada));
            // Anulada sin movimiento (versión vieja): las unidades volvieron al carrito en anulada_en
            Timestamp anuladaEn = venta.getTimestamp("anulada_en");
            if (anulada && anuladaEn != null && !anulacionesConMovimiento.contains(venta.getId())) {
                eventos.add(new CuadreInventario.Evento(sku, anuladaEn.toDate(), q, CuadreInventario.Clase.ANULACION,
                        venta.getId(), vendedor, MovimientoStock.ANULACION, false));
            }
        }
        Map<String, Date> fechasVentas = new HashMap<>();
        for (DocumentSnapshot v : ventas.values()) {
            Timestamp ts = v.getTimestamp("timestamp");
            if (ts != null) fechasVentas.put(v.getId(), ts.toDate());
        }
        return CuadreInventario.ventasSinMovimiento(fechasVentas, ventasConMovimiento, desde, hasta);
    }

    private static CuadreInventario.Evento evento(RegistroBitacora m, long efecto, CuadreInventario.Clase clase,
                                                  @Nullable String ventaId, String quien) {
        return new CuadreInventario.Evento(m.getProductoId(), m.getFecha(), efecto, clase, ventaId, quien, m.getTipo(), false);
    }

    // ---------------------------------------------------------------- bodega

    private void leerBodega(BitacoraRepository.Catalogos c, List<CuadreInventario.Evento> eventos,
                            List<CuadreInventario.Observacion> observaciones, Map<String, Long> stock,
                            Executor entrega, Callback callback) throws Exception {
        // También los inactivos: un fusionado suma su historia al que se quedó
        List<String> productos = new ArrayList<>(c.productos.keySet());
        Collections.sort(productos);
        for (String sku : productos) {
            Long s = c.stockAlmacen.get(sku);
            stock.put(sku, s != null ? s : 0);
        }
        for (int i = 0; i < productos.size(); i += PRODUCTOS_EN_PARALELO) {
            List<String> lote = productos.subList(i, Math.min(productos.size(), i + PRODUCTOS_EN_PARALELO));
            int hechos = i;
            entrega.execute(() -> callback.onAvance("bodega " + hechos + "/" + productos.size()));
            List<Task<List<RegistroBitacora>>> lecturas = new ArrayList<>();
            for (String sku : lote) {
                lecturas.add(bitacora.leerTodo(db.collection("inventario_maestro").document(sku).collection("movimientos")));
            }
            Tasks.await(Tasks.whenAll(lecturas));
            for (Task<List<RegistroBitacora>> t : lecturas) {
                for (RegistroBitacora m : t.getResult()) agregarDeBodega(m, c, eventos, observaciones);
            }
        }
    }

    private static void agregarDeBodega(RegistroBitacora m, BitacoraRepository.Catalogos c,
                                        List<CuadreInventario.Evento> eventos,
                                        List<CuadreInventario.Observacion> observaciones) {
        if (m.getFecha() == null) return;
        String tipo = m.getTipo();
        observaciones.add(new CuadreInventario.Observacion(m.getProductoId(), m.getFecha(), m.getAntes(), m.getDespues(),
                MovimientoMaestro.FUSION_ENTRADA.equals(tipo)));
        CuadreInventario.Clase clase;
        switch (tipo) {
            case MovimientoMaestro.ENVIO: clase = CuadreInventario.Clase.RETIRADO; break;
            case MovimientoMaestro.ANULACION: clase = CuadreInventario.Clase.ANULACION; break;
            case MovimientoMaestro.FUSION_ENTRADA:
            case MovimientoMaestro.FUSION_SALIDA: clase = CuadreInventario.Clase.FUSION; break;
            default: clase = CuadreInventario.Clase.RECIBIDO; break; // CREACION, REACTIVACION, AGREGAR, RETIRO
        }
        // Las anulaciones de la bodega no tienen venta en la bodega: no se emparejan
        eventos.add(new CuadreInventario.Evento(m.getProductoId(), m.getFecha(), m.variacion(), clase, null,
                c.nombreUsuario(m), tipo, false));
    }

    // ---------------------------------------------------------------- lectura

    /** Toda la consulta, de a {@value #LOTE}. Corre en el hilo de trabajo. */
    private static List<DocumentSnapshot> leer(Query base) throws Exception {
        List<DocumentSnapshot> todo = new ArrayList<>();
        DocumentSnapshot ultimo = null;
        while (true) {
            Query q = base.limit(LOTE);
            if (ultimo != null) q = q.startAfter(ultimo);
            List<DocumentSnapshot> docs = Tasks.await(q.get(Source.SERVER)).getDocuments();
            todo.addAll(docs);
            if (docs.size() < LOTE) return todo;
            ultimo = docs.get(docs.size() - 1);
        }
    }
}
