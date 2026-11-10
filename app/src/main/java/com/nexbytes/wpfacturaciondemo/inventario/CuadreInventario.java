package com.nexbytes.wpfacturaciondemo.inventario;

import androidx.annotation.Nullable;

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
import java.util.function.Function;

/**
 * Cuadre de inventario de un lugar (un carrito o la bodega) en un rango de fechas, por producto:
 * Inicial + Recibido − Vendido + Anulado − Retirado = Debería haber, contra lo que hay.
 *
 * Los eventos son los cambios de stock que se conocen (ventas de ventas/items, que existen con
 * cualquier versión; envíos, retiros y anulaciones de la bitácora). Las observaciones son los
 * "antes"/"después" de los movimientos: el stock real en un momento. El Inicial sale de una
 * observación (la primera del rango o, si no hay, la última anterior) ajustada con los eventos
 * entre esa observación y el inicio del rango; sin ninguna, se calcula hacia atrás desde el stock
 * actual y la fila no puede mostrar una diferencia (no hay referencia).
 *
 * Un producto fusionado se suma al que se quedó (CadenaFusion). Sin tipos de Firestore: se prueba en
 * la JVM.
 */
public final class CuadreInventario {

    private CuadreInventario() {}

    public enum Clase {
        /** Venta (efecto negativo). */
        VENTA,
        /** Unidades que volvieron por una anulación (efecto positivo). */
        ANULACION,
        /** Envío recibido por el carrito, o entrada a la bodega. */
        RECIBIDO,
        /** Retiro del carrito, o salida de la bodega. */
        RETIRADO,
        /**
         * Pase de una fusión: resta al duplicado y suma al que se quedó. En la fila unida se compensa;
         * no va en ninguna columna.
         */
        FUSION
    }

    /** Un cambio de stock conocido. */
    public static final class Evento {
        public final String productoId;
        public final Date fecha;
        /** Con signo: lo que suma o resta al stock del lugar. */
        public final long efecto;
        public final Clase clase;
        /** Venta a la que pertenece (venta o su anulación); null si no es de una venta. */
        @Nullable public final String ventaId;
        @Nullable public final String quien;
        /** Tipo guardado del movimiento, para describirlo (AGREGAR, ENVIO…); null en una venta. */
        @Nullable public final String tipo;
        /** Venta que después se anuló y devolvió las unidades a este lugar. */
        public final boolean anulada;

        public Evento(String productoId, Date fecha, long efecto, Clase clase, @Nullable String ventaId,
                      @Nullable String quien, @Nullable String tipo, boolean anulada) {
            this.productoId = productoId;
            this.fecha = fecha;
            this.efecto = efecto;
            this.clase = clase;
            this.ventaId = ventaId;
            this.quien = quien;
            this.tipo = tipo;
            this.anulada = anulada;
        }
    }

    /** El stock real de un producto en un momento: "antes" y "después" de un movimiento. */
    public static final class Observacion {
        public final String productoId;
        public final Date fecha;
        public final long antes;
        public final long despues;
        /** Movimiento de fusión en el producto que se quedó: desde ahí su stock incluye el del duplicado. */
        public final boolean fusion;

        public Observacion(String productoId, Date fecha, long antes, long despues, boolean fusion) {
            this.productoId = productoId;
            this.fecha = fecha;
            this.antes = antes;
            this.despues = despues;
            this.fusion = fusion;
        }
    }

    public enum FuenteInicial {
        /** "Antes" del primer movimiento del rango, menos lo que pasó antes de él en el rango. */
        MOVIMIENTO_DEL_RANGO,
        /** "Después" del último movimiento anterior al rango, más lo que pasó hasta el inicio. */
        MOVIMIENTO_ANTERIOR,
        /** Sin movimientos: calculado hacia atrás desde el stock actual. No permite ver diferencias. */
        CALCULADO
    }

    public static final class Fila {
        public final String productoId;
        /** Productos fusionados que se sumaron a este. */
        public final Set<String> fusionados;
        public final long inicial;
        public final FuenteInicial fuenteInicial;
        @Nullable public final Date fechaReferencia;
        public final long recibido;
        public final long vendido;
        public final long anulado;
        public final long retirado;
        public final long deberia;
        public final long hay;
        /** El "hay" es el stock de hoy (true) o el calculado al final del rango. */
        public final boolean hayEsActual;
        /** Operaciones del rango, en orden. */
        public final List<Evento> operaciones;

        Fila(String productoId, Set<String> fusionados, long inicial, FuenteInicial fuenteInicial,
             @Nullable Date fechaReferencia, long recibido, long vendido, long anulado, long retirado,
             long hay, boolean hayEsActual, List<Evento> operaciones) {
            this.productoId = productoId;
            this.fusionados = fusionados;
            this.inicial = inicial;
            this.fuenteInicial = fuenteInicial;
            this.fechaReferencia = fechaReferencia;
            this.recibido = recibido;
            this.vendido = vendido;
            this.anulado = anulado;
            this.retirado = retirado;
            this.deberia = inicial + recibido - vendido + anulado - retirado;
            this.hay = hay;
            this.hayEsActual = hayEsActual;
            this.operaciones = operaciones;
        }

        /** Hay − Debería: negativo, faltan; positivo, sobran. */
        public long diferencia() { return hay - deberia; }

        /** Sin referencia la diferencia es 0 por construcción: no dice nada. */
        public boolean tieneReferencia() { return fuenteInicial != FuenteInicial.CALCULADO; }

        public boolean tieneDiferencia() { return tieneReferencia() && diferencia() != 0; }

        @Override public String toString() {
            return productoId + " inicial=" + inicial + "(" + fuenteInicial + ") +" + recibido + " -" + vendido
                    + " +" + anulado + " -" + retirado + " = " + deberia + " hay=" + hay;
        }
    }

    /** Diferencias arriba (la mayor primero), luego las que cuadran y al final las sin referencia. */
    public static final Comparator<Fila> ORDEN = Comparator
            .comparingInt((Fila f) -> f.tieneDiferencia() ? 0 : f.tieneReferencia() ? 1 : 2)
            .thenComparing(f -> -Math.abs(f.diferencia()))
            .thenComparing(f -> f.productoId);

    /**
     * @param desde       inicio del rango (incluido)
     * @param hasta       fin del rango (excluido); null es hasta ahora
     * @param eventos     cambios conocidos desde antes de la observación anterior hasta ahora
     * @param stockActual stock de hoy por producto (sin documento = 0)
     * @param fusionadoEn producto con el que se fusionó cada uno, o null
     */
    public static List<Fila> calcular(Date desde, @Nullable Date hasta, List<Evento> eventos,
                                      List<Observacion> observaciones, Map<String, Long> stockActual,
                                      Function<String, String> fusionadoEn) {
        Map<String, String> destinos = new HashMap<>();
        Function<String, String> destino = id -> destinos.computeIfAbsent(id, x -> CadenaFusion.destino(x, fusionadoEn));

        Map<String, Set<String>> miembros = new LinkedHashMap<>();
        Map<String, List<Evento>> eventosPorFila = new HashMap<>();
        Map<String, List<Observacion>> observacionesPorProducto = new HashMap<>();
        Map<String, Long> hoyPorFila = new HashMap<>();
        for (Evento e : eventos) {
            String fila = destino.apply(e.productoId);
            miembro(miembros, fila, e.productoId);
            eventosPorFila.computeIfAbsent(fila, k -> new ArrayList<>()).add(e);
        }
        for (Observacion o : observaciones) {
            miembro(miembros, destino.apply(o.productoId), o.productoId);
            observacionesPorProducto.computeIfAbsent(o.productoId, k -> new ArrayList<>()).add(o);
        }
        for (Map.Entry<String, Long> s : stockActual.entrySet()) {
            String fila = destino.apply(s.getKey());
            miembro(miembros, fila, s.getKey());
            hoyPorFila.merge(fila, s.getValue(), Long::sum);
        }

        List<Fila> filas = new ArrayList<>();
        for (Map.Entry<String, Set<String>> m : miembros.entrySet()) {
            String fila = m.getKey();
            List<Evento> propios = eventosPorFila.getOrDefault(fila, Collections.emptyList());
            propios.sort(Comparator.comparing(e -> e.fecha));
            Long hoy = hoyPorFila.get(fila);
            Fila f = fila(fila, m.getValue(), desde, hasta, propios,
                    validas(fila, m.getValue(), observacionesPorProducto), hoy != null ? hoy : 0);
            if (f.inicial != 0 || f.hay != 0 || !f.operaciones.isEmpty()) filas.add(f);
        }
        filas.sort(ORDEN);
        return filas;
    }

    private static void miembro(Map<String, Set<String>> miembros, String fila, String producto) {
        miembros.computeIfAbsent(fila, k -> new HashSet<>()).add(producto);
    }

    /**
     * Observaciones que describen el stock de toda la fila. Sin fusionados, todas las del producto. Con
     * fusionados, solo las del que se quedó desde su última fusión: antes, cada uno tenía su stock.
     */
    private static List<Observacion> validas(String fila, Set<String> miembros, Map<String, List<Observacion>> porProducto) {
        List<Observacion> propias = new ArrayList<>(porProducto.getOrDefault(fila, Collections.emptyList()));
        propias.sort(Comparator.comparing(o -> o.fecha));
        if (miembros.size() <= 1) return propias;
        Date fusion = null;
        for (Observacion o : propias) if (o.fusion) fusion = o.fecha;
        List<Observacion> desdeFusion = new ArrayList<>();
        if (fusion == null) return desdeFusion;
        for (Observacion o : propias) {
            if (o.fecha.before(fusion)) continue;
            // El "antes" de la fusión no tiene las unidades del duplicado; para la fila unida, el pase
            // es interno: su stock en ese momento es el "después"
            desdeFusion.add(o.fusion ? new Observacion(o.productoId, o.fecha, o.despues, o.despues, true) : o);
        }
        return desdeFusion;
    }

    private static Fila fila(String fila, Set<String> miembros, Date desde, @Nullable Date hasta,
                             List<Evento> eventos, List<Observacion> observaciones, long hoy) {
        // Stock al inicio del rango
        long inicial;
        FuenteInicial fuente;
        Date referencia;
        Observacion primeraDelRango = null;
        Observacion ultimaAnterior = null;
        for (Observacion o : observaciones) {
            if (o.fecha.before(desde)) ultimaAnterior = o;
            else if (primeraDelRango == null) primeraDelRango = o;
        }
        if (primeraDelRango != null) {
            inicial = primeraDelRango.antes - suma(eventos, desde, primeraDelRango.fecha);
            fuente = FuenteInicial.MOVIMIENTO_DEL_RANGO;
            referencia = primeraDelRango.fecha;
        } else if (ultimaAnterior != null) {
            inicial = ultimaAnterior.despues + sumaDespuesDe(eventos, ultimaAnterior.fecha, desde);
            fuente = FuenteInicial.MOVIMIENTO_ANTERIOR;
            referencia = ultimaAnterior.fecha;
        } else {
            inicial = hoy - suma(eventos, desde, null);
            fuente = FuenteInicial.CALCULADO;
            referencia = null;
        }

        // Lo del rango, con las ventas anuladas dentro del rango fuera de Vendido y de Anulado
        List<Evento> delRango = new ArrayList<>();
        for (Evento e : eventos) if (dentro(e.fecha, desde, hasta)) delRango.add(e);
        Set<String> parejas = parejasDentro(delRango);
        long recibido = 0, vendido = 0, anulado = 0, retirado = 0;
        for (Evento e : delRango) {
            boolean pareja = e.ventaId != null && parejas.contains(e.ventaId + "|" + e.productoId);
            switch (e.clase) {
                case VENTA: if (!pareja) vendido -= e.efecto; break;
                case ANULACION: if (!pareja) anulado += e.efecto; break;
                case RECIBIDO: recibido += e.efecto; break;
                case RETIRADO: retirado -= e.efecto; break;
                default: break;
            }
        }
        boolean actual = hasta == null;
        long hay = actual ? hoy : hoy - suma(eventos, hasta, null);
        Set<String> fusionados = new HashSet<>(miembros);
        fusionados.remove(fila);
        return new Fila(fila, fusionados, inicial, fuente, referencia, recibido, vendido, anulado, retirado,
                hay, actual, delRango);
    }

    /** Venta y su anulación, las dos dentro del rango: se compensan. */
    private static Set<String> parejasDentro(List<Evento> delRango) {
        Set<String> ventas = new HashSet<>();
        Set<String> anulaciones = new HashSet<>();
        for (Evento e : delRango) {
            if (e.ventaId == null) continue;
            String clave = e.ventaId + "|" + e.productoId;
            if (e.clase == Clase.VENTA) ventas.add(clave);
            else if (e.clase == Clase.ANULACION) anulaciones.add(clave);
        }
        ventas.retainAll(anulaciones);
        return ventas;
    }

    /** Efectos con desde ≤ fecha &lt; hasta (hasta null: sin límite). */
    private static long suma(List<Evento> eventos, Date desde, @Nullable Date hasta) {
        long total = 0;
        for (Evento e : eventos) if (dentro(e.fecha, desde, hasta)) total += e.efecto;
        return total;
    }

    /** Efectos con despuesDe &lt; fecha &lt; hasta: el de despuesDe ya está en su "después". */
    private static long sumaDespuesDe(List<Evento> eventos, Date despuesDe, Date hasta) {
        long total = 0;
        for (Evento e : eventos) if (e.fecha.after(despuesDe) && e.fecha.before(hasta)) total += e.efecto;
        return total;
    }

    /**
     * Ventas del rango sin ningún movimiento VENTA en la bitácora del carrito: las hizo un teléfono con
     * una versión anterior a la v2, que no escribía movimientos. El cuadre las cuenta igual (salen de
     * ventas/items), pero el Inicial puede no tener referencia y el carrito no se puede auditar con la
     * bitácora.
     *
     * @param ventas              id de venta → su timestamp
     * @param ventasConMovimiento ref de cada movimiento VENTA del carrito
     */
    public static int ventasSinMovimiento(Map<String, Date> ventas, Set<String> ventasConMovimiento,
                                          Date desde, @Nullable Date hasta) {
        int n = 0;
        for (Map.Entry<String, Date> v : ventas.entrySet()) {
            if (v.getValue() != null && dentro(v.getValue(), desde, hasta) && !ventasConMovimiento.contains(v.getKey())) n++;
        }
        return n;
    }

    private static boolean dentro(Date fecha, Date desde, @Nullable Date hasta) {
        return !fecha.before(desde) && (hasta == null || fecha.before(hasta));
    }
}
