package com.nexbytes.wpfacturaciondemo.emulador;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.Source;
import com.nexbytes.wpfacturaciondemo.inventario.MovimientoMaestro;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Lee el estado real del servidor como ADMIN y comprueba la cadena de movimientos. */
public final class Estado {

    private Estado() {}

    public static final class Movimiento {
        public final String id;
        public final String tipo;
        public final String producto;
        public final String origen;
        public final long cantidad;
        public final long antes;
        public final long despues;
        public final String ref;
        public final boolean alAlmacen;
        public final String uid;
        public final Long appVersion;
        public final String carritoId;
        final Timestamp fecha;

        Movimiento(DocumentSnapshot d) {
            id = d.getId();
            tipo = d.getString("tipo");
            producto = d.getString("producto_id");
            origen = d.getString("producto_origen");
            cantidad = largo(d.getLong("cantidad"));
            antes = largo(d.getLong("antes"));
            despues = largo(d.getLong("despues"));
            ref = d.getString("ref");
            alAlmacen = Boolean.TRUE.equals(d.getBoolean("al_almacen"));
            uid = d.getString("uid");
            appVersion = d.getLong("app_version");
            carritoId = d.getString("carrito_id");
            fecha = d.getTimestamp("timestamp");
        }

        @Override public String toString() {
            return tipo + " " + producto + " " + cantidad + " (" + antes + "→" + despues + ")"
                    + (alAlmacen ? " al_almacen" : "") + (origen != null ? " de " + origen : "");
        }
    }

    private static long largo(Long valor) {
        return valor != null ? valor : 0;
    }

    private static com.google.firebase.firestore.FirebaseFirestore db() {
        return BancoPruebas.admin.firebase.firestore;
    }

    public static Map<String, Long> maestro() throws Exception {
        Map<String, Long> stock = new HashMap<>();
        for (DocumentSnapshot d : EntornoEmulador.esperar(db().collection("inventario_maestro").get(Source.SERVER))) {
            stock.put(d.getId(), largo(d.getLong("stock_almacen")));
        }
        return stock;
    }

    public static long maestro(String sku) throws Exception {
        return largo(EntornoEmulador.esperar(db().collection("inventario_maestro").document(sku).get(Source.SERVER))
                .getLong("stock_almacen"));
    }

    public static Map<String, Long> carrito(String carritoId) throws Exception {
        Map<String, Long> stock = new HashMap<>();
        for (DocumentSnapshot d : EntornoEmulador.esperar(
                db().collection("carritos").document(carritoId).collection("stock").get(Source.SERVER))) {
            stock.put(d.getId(), largo(d.getLong("cantidad_disponible")));
        }
        return stock;
    }

    /** Cantidad en el carrito; -1 si no existe el documento de stock. */
    public static long carrito(String carritoId, String sku) throws Exception {
        Long cantidad = carrito(carritoId).get(sku);
        return cantidad != null ? cantidad : -1;
    }

    public static DocumentSnapshot documento(String coleccion, String id) throws Exception {
        return EntornoEmulador.esperar(db().collection(coleccion).document(id).get(Source.SERVER));
    }

    public static List<Movimiento> movimientos(String carritoId) throws Exception {
        List<Movimiento> lista = new ArrayList<>();
        for (DocumentSnapshot d : EntornoEmulador.esperar(
                db().collection("carritos").document(carritoId).collection("movimientos").get(Source.SERVER))) {
            lista.add(new Movimiento(d));
        }
        lista.sort(Comparator.<Movimiento, Timestamp>comparing(m -> m.fecha).thenComparing(m -> m.id));
        return lista;
    }

    /** Bitácora de la bodega de un producto, en orden. */
    public static List<Movimiento> movimientosMaestro(String sku) throws Exception {
        List<Movimiento> lista = new ArrayList<>();
        for (DocumentSnapshot d : EntornoEmulador.esperar(db().collection("inventario_maestro").document(sku)
                .collection("movimientos").get(Source.SERVER))) {
            lista.add(new Movimiento(d));
        }
        lista.sort(Comparator.<Movimiento, Timestamp>comparing(m -> m.fecha).thenComparing(m -> m.id));
        return lista;
    }

    /**
     * Recorre la bitácora de la bodega: parte de stockInicial, cada "antes" debe ser el "después"
     * anterior, la diferencia debe cuadrar con el tipo y el último valor debe ser stock_almacen.
     */
    public static List<String> problemasCadenaMaestro(String sku, long stockInicial, long stockActual) throws Exception {
        List<String> problemas = new ArrayList<>();
        long previo = stockInicial;
        for (Movimiento m : movimientosMaestro(sku)) {
            if (m.antes != previo) problemas.add(sku + ": salto en maestro " + m + ", se esperaba antes=" + previo);
            if (m.despues != m.antes + MovimientoMaestro.cantidadConSigno(m.tipo, m.cantidad)
                    || (MovimientoMaestro.FUSION_SALIDA.equals(m.tipo) && m.despues != 0)) {
                problemas.add(sku + ": no cuadra en maestro " + m);
            }
            if (m.despues < 0) problemas.add(sku + ": bodega negativa " + m);
            previo = m.despues;
        }
        if (previo != stockActual) {
            problemas.add(sku + ": stock_almacen " + stockActual + ", bitácora del maestro " + previo);
        }
        return problemas;
    }

    public static String textoMovimientos(String carritoId, String sku) throws Exception {
        List<String> filas = new ArrayList<>();
        for (Movimiento m : movimientos(carritoId)) {
            if (sku == null || sku.equals(m.producto) || sku.equals(m.origen)) filas.add(m.toString());
        }
        return filas.isEmpty() ? "sin movimientos" : String.join("; ", filas);
    }

    /**
     * Recorre los movimientos del carrito en orden: cada "antes" debe ser el "después" anterior,
     * la diferencia debe cuadrar con el tipo, y el último valor debe ser el stock actual.
     * Vacío si todo cuadra. Las anulaciones al_almacen no tocan el carrito y se saltan.
     */
    public static List<String> problemasCadena(String carritoId) throws Exception {
        List<String> problemas = new ArrayList<>();
        Map<String, Long> valor = new HashMap<>();
        for (Movimiento m : movimientos(carritoId)) {
            if (m.alAlmacen) continue;
            long previo = valor.containsKey(m.producto) ? valor.get(m.producto) : 0;
            if (m.antes != previo) problemas.add(carritoId + ": salto en " + m + ", se esperaba antes=" + previo);
            if ("FUSION".equals(m.tipo)) {
                long enDuplicado = valor.containsKey(m.origen) ? valor.get(m.origen) : 0;
                if (enDuplicado != m.cantidad) {
                    problemas.add(carritoId + ": " + m + " mueve " + m.cantidad + " y el duplicado tenía " + enDuplicado);
                }
                valor.put(m.origen, 0L);
            }
            if (!cuadra(m)) problemas.add(carritoId + ": no cuadra " + m);
            valor.put(m.producto, m.despues);
        }
        Map<String, Long> stock = carrito(carritoId);
        Set<String> productos = new HashSet<>(stock.keySet());
        productos.addAll(valor.keySet());
        for (String sku : productos) {
            long actual = stock.containsKey(sku) ? stock.get(sku) : 0;
            long segunBitacora = valor.containsKey(sku) ? valor.get(sku) : 0;
            if (actual != segunBitacora) {
                problemas.add(carritoId + "/" + sku + ": stock " + actual + ", bitácora " + segunBitacora);
            }
            if (actual < 0) problemas.add(carritoId + "/" + sku + ": stock negativo " + actual);
        }
        return problemas;
    }

    private static boolean cuadra(Movimiento m) {
        switch (m.tipo) {
            case "VENTA": return m.despues == m.antes - m.cantidad;
            case "RETIRO": return m.despues == 0 && m.cantidad == m.antes;
            default: return m.despues == m.antes + m.cantidad;
        }
    }

    /** Unidades de ventas no anuladas, sumando los items reales. */
    public static long vendidasNoAnuladas() throws Exception {
        Set<String> anuladas = new HashSet<>();
        for (DocumentSnapshot d : EntornoEmulador.esperar(
                db().collection("ventas").whereEqualTo("anulada", true).get(Source.SERVER))) {
            anuladas.add(d.getId());
        }
        long unidades = 0;
        for (DocumentSnapshot d : EntornoEmulador.esperar(db().collectionGroup("items").get(Source.SERVER))) {
            if (!anuladas.contains(d.getString("ticket_id"))) unidades += largo(d.getLong("cantidad"));
        }
        return unidades;
    }

    /** Cada venta debe tener su movimiento VENTA y cada anulada su ANULACION, con id fijo. */
    public static List<String> ventasSinMovimiento() throws Exception {
        List<String> problemas = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (String carritoId : new String[]{BancoPruebas.CARRITO_1, BancoPruebas.CARRITO_2}) {
            for (Movimiento m : movimientos(carritoId)) ids.add(m.id);
        }
        for (DocumentSnapshot d : EntornoEmulador.esperar(db().collection("ventas").get(Source.SERVER))) {
            if (!ids.contains(d.getId() + "_venta_000")) problemas.add("Venta sin movimiento: " + d.getId());
            boolean anulada = Boolean.TRUE.equals(d.getBoolean("anulada"));
            if (anulada != ids.contains(d.getId() + "_anulacion_000")) {
                problemas.add("Anulación y movimiento no coinciden: " + d.getId() + " anulada=" + anulada);
            }
        }
        return problemas;
    }
}
