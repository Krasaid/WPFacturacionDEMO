package com.nexbytes.wpfacturaciondemo.misarticulos;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Corte de artículos de un día en un carrito: por producto, cuánto había al empezar, cuánto entró,
 * cuánto se vendió, devolvió y retiró, y cuánto queda. Sale de carritos/{id}/movimientos del día.
 * Sin tipos de Firestore ni de Android, para probarla en la JVM.
 */
public final class CorteArticulos {

    private CorteArticulos() {}

    /** Un movimiento de stock del día (MovimientoStock), en orden de hora. */
    public static final class Movimiento {
        final String tipo;
        final String productoId;
        final String nombre;
        final long cantidad;
        final long antes;
        final long despues;
        final String uid;
        final boolean alAlmacen;
        final String origenId;
        final String origenNombre;

        public Movimiento(String tipo, String productoId, String nombre, long cantidad, long antes, long despues,
                          String uid, boolean alAlmacen, String origenId, String origenNombre) {
            this.tipo = tipo;
            this.productoId = productoId;
            this.nombre = nombre;
            this.cantidad = cantidad;
            this.antes = antes;
            this.despues = despues;
            this.uid = uid;
            this.alAlmacen = alAlmacen;
            this.origenId = origenId;
            this.origenNombre = origenNombre;
        }
    }

    public static final class Fila {
        private final String sku;
        private String nombre;
        private long inicio;
        private long recibido;
        private long vendidoPorTi;
        private long vendidoPorOtros;
        private long devuelto;
        private long retirado;
        private Long queda;

        Fila(String sku, String nombre) {
            this.sku = sku;
            this.nombre = nombre;
        }

        public String getSku() { return sku; }
        public String getNombre() { return nombre != null ? nombre : sku; }
        public long getInicio() { return inicio; }
        /** ENVIO y FUSION (unidades de un duplicado que pasaron a este producto). */
        public long getRecibido() { return recibido; }
        public long getVendido() { return vendidoPorTi + vendidoPorOtros; }
        public long getVendidoPorTi() { return vendidoPorTi; }
        public long getVendidoPorOtros() { return vendidoPorOtros; }
        /** ANULACION que devolvió unidades al carrito. */
        public long getDevuelto() { return devuelto; }
        /** RETIRO, y las unidades de un duplicado que pasaron a otro producto al fusionarlo. */
        public long getRetirado() { return retirado; }
        /** Lo que queda al cerrar el día; null si no se sabe (día viejo sin movimientos). */
        public Long getQueda() { return queda; }

        /** inicio + recibido − vendido + devuelto − retirado. */
        public long getEsperado() { return inicio + recibido - getVendido() + devuelto - retirado; }

        /** true si las cuentas dan lo que queda (o si no hay con qué comparar). */
        public boolean cuadra() { return queda == null || getEsperado() == queda; }
    }

    public static final class Corte {
        private final List<Fila> filas;
        private final boolean sinMovimientos;

        Corte(List<Fila> filas, boolean sinMovimientos) {
            this.filas = Collections.unmodifiableList(filas);
            this.sinMovimientos = sinMovimientos;
        }

        /** Por nombre. */
        public List<Fila> getFilas() { return filas; }

        /**
         * El día no tiene movimientos registrados (antes de la versión con historial): solo se
         * muestra lo vendido y lo que queda.
         */
        public boolean isSinMovimientos() { return sinMovimientos; }

        public boolean hayVentasDeOtros() {
            for (Fila f : filas) if (f.vendidoPorOtros > 0) return true;
            return false;
        }

        public long getVendido() {
            long total = 0;
            for (Fila f : filas) total += f.getVendido();
            return total;
        }

        /** Suma de lo que queda (las filas sin dato no cuentan). */
        public long getQueda() {
            long total = 0;
            for (Fila f : filas) if (f.queda != null) total += f.queda;
            return total;
        }

        public int getFilasQueNoCuadran() {
            int n = 0;
            for (Fila f : filas) if (!f.cuadra()) n++;
            return n;
        }
    }

    /**
     * @param movimientos  movimientos del día del carrito, del más antiguo al más reciente
     * @param stockActual  sku -> (nombre, cantidad_disponible) del carrito ahora; solo para hoy. Para
     *                     un día pasado, null: lo que queda es el "después" del último movimiento.
     * @param miUid        para separar lo vendido por el vendedor de lo vendido por otros
     */
    public static Corte calcular(List<Movimiento> movimientos, Map<String, Stock> stockActual, String miUid) {
        Map<String, Fila> filas = new LinkedHashMap<>();
        Map<String, Long> ultimoDespues = new LinkedHashMap<>();

        for (Movimiento m : movimientos) {
            // Anulación de un producto ya retirado: las unidades fueron a la bodega, no al carrito
            if (m.alAlmacen || m.productoId == null) continue;

            Fila f = fila(filas, m.productoId, m.nombre, m.antes);
            switch (m.tipo) {
                case "ENVIO":
                case "FUSION":
                    f.recibido += m.cantidad;
                    break;
                case "VENTA":
                    if (miUid != null && miUid.equals(m.uid)) f.vendidoPorTi += m.cantidad;
                    else f.vendidoPorOtros += m.cantidad;
                    break;
                case "ANULACION":
                    f.devuelto += m.cantidad;
                    break;
                case "RETIRO":
                    f.retirado += m.cantidad;
                    break;
                default:
                    break;
            }
            ultimoDespues.put(m.productoId, m.despues);

            // En una fusión, el duplicado pierde esas unidades (su stock del carrito se borró sin
            // un movimiento propio). Si no había otro movimiento suyo hoy, tenía justo esas.
            if ("FUSION".equals(m.tipo) && m.origenId != null) {
                Fila origen = fila(filas, m.origenId, m.origenNombre, m.cantidad);
                origen.retirado += m.cantidad;
                ultimoDespues.put(m.origenId, 0L);
            }
        }

        if (stockActual != null) {
            // Hoy: también los productos del carrito que no se movieron, y lo que queda es el stock real
            for (Map.Entry<String, Stock> e : stockActual.entrySet()) {
                if (!filas.containsKey(e.getKey())) fila(filas, e.getKey(), e.getValue().nombre, e.getValue().cantidad);
            }
            for (Fila f : filas.values()) {
                Stock s = stockActual.get(f.sku);
                f.queda = s != null ? s.cantidad : 0L;
            }
        } else {
            for (Fila f : filas.values()) {
                Long despues = ultimoDespues.get(f.sku);
                f.queda = despues != null ? despues : f.inicio;
            }
        }
        return new Corte(ordenar(filas), false);
    }

    /**
     * Día sin movimientos registrados: lo vendido sale de las ventas del vendedor y lo que queda,
     * del stock actual (solo si es hoy; si no, queda sin dato).
     */
    public static Corte sinMovimientos(List<ResumenArticulos.Producto> vendidos, Map<String, Stock> stockActual) {
        Map<String, Fila> filas = new LinkedHashMap<>();
        for (ResumenArticulos.Producto p : vendidos) {
            Fila f = fila(filas, p.getSku(), p.getNombre(), 0);
            f.vendidoPorTi = p.getUnidades();
        }
        if (stockActual != null) {
            for (Map.Entry<String, Stock> e : stockActual.entrySet()) {
                if (!filas.containsKey(e.getKey())) fila(filas, e.getKey(), e.getValue().nombre, 0);
            }
        }
        for (Fila f : filas.values()) {
            Stock s = stockActual != null ? stockActual.get(f.sku) : null;
            f.queda = stockActual == null ? null : (s != null ? s.cantidad : 0L);
            f.inicio = 0; // no se sabe: no se muestra
        }
        return new Corte(ordenar(filas), true);
    }

    /** Stock actual de un producto en el carrito. */
    public static final class Stock {
        final String nombre;
        final long cantidad;

        public Stock(String nombre, long cantidad) {
            this.nombre = nombre;
            this.cantidad = cantidad;
        }
    }

    private static Fila fila(Map<String, Fila> filas, String sku, String nombre, long inicio) {
        Fila f = filas.get(sku);
        if (f == null) {
            f = new Fila(sku, nombre);
            f.inicio = inicio;
            filas.put(sku, f);
        } else if (f.nombre == null) {
            f.nombre = nombre;
        }
        return f;
    }

    private static List<Fila> ordenar(Map<String, Fila> filas) {
        List<Fila> lista = new ArrayList<>(filas.values());
        lista.sort((a, b) -> a.getNombre().compareToIgnoreCase(b.getNombre()));
        return lista;
    }
}
