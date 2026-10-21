package com.nexbytes.wpfacturaciondemo.misarticulos;

import com.nexbytes.wpfacturaciondemo.inventario.CadenaFusion;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;

/**
 * Artículos vendidos por un vendedor: por día y producto, y combinados en un período.
 * Sin tipos de Firestore ni de Android, para probarla en la JVM.
 *
 * Los totales salen de los items de las ventas no anuladas, así que coinciden con el corte del
 * vendedor: total = suma de total_ticket, ganancia = suma de ganancia_vendedor_total y tickets =
 * ventas no anuladas (cada venta tiene al menos un item).
 */
public final class ResumenArticulos {

    private ResumenArticulos() {}

    /** Un item de venta (ventas/{id}/items) con lo que este resumen necesita. */
    public static final class Item {
        final String ticketId;
        final String sku;
        final String nombre;
        final String fecha;
        final long cantidad;
        final double subtotal;
        final double gananciaVendedor;

        public Item(String ticketId, String sku, String nombre, String fecha,
                    long cantidad, double subtotal, double gananciaVendedor) {
            this.ticketId = ticketId;
            this.sku = sku;
            this.nombre = nombre;
            this.fecha = fecha;
            this.cantidad = cantidad;
            this.subtotal = subtotal;
            this.gananciaVendedor = gananciaVendedor;
        }
    }

    /** Lo vendido de un producto (en un día o en un período). */
    public static final class Producto {
        private final String sku;
        private String nombre;
        private long unidades;
        private double total;
        private double ganancia;

        public Producto(String sku, String nombre, long unidades, double total, double ganancia) {
            this.sku = sku;
            this.nombre = nombre;
            this.unidades = unidades;
            this.total = total;
            this.ganancia = ganancia;
        }

        void sumar(long unidades, double total, double ganancia) {
            this.unidades += unidades;
            this.total += total;
            this.ganancia += ganancia;
        }

        public String getSku() { return sku; }
        public String getNombre() { return nombre != null ? nombre : sku; }
        public long getUnidades() { return unidades; }
        public double getTotal() { return redondear(total); }
        public double getGanancia() { return redondear(ganancia); }
    }

    /** Lo vendido en un día, por sku original (sin unificar fusiones: eso se hace al combinar). */
    public static final class Dia {
        private final String fecha;
        private final long tickets;
        private final Map<String, Producto> productos;

        public Dia(String fecha, long tickets, Map<String, Producto> productos) {
            this.fecha = fecha;
            this.tickets = tickets;
            this.productos = productos;
        }

        public String getFecha() { return fecha; }
        public long getTickets() { return tickets; }
        public Collection<Producto> getProductos() { return productos.values(); }
    }

    /** Resultado de un período (Hoy, un día o un Mes). */
    public static final class Periodo {
        private final List<Producto> productos;
        private final long articulos;
        private final long tickets;
        private final double total;
        private final double ganancia;

        Periodo(List<Producto> productos, long articulos, long tickets, double total, double ganancia) {
            this.productos = Collections.unmodifiableList(productos);
            this.articulos = articulos;
            this.tickets = tickets;
            this.total = total;
            this.ganancia = ganancia;
        }

        /** Ordenados por unidades (más vendidos primero); a igual unidades, por total. */
        public List<Producto> getProductos() { return productos; }
        public long getArticulos() { return articulos; }
        public long getTickets() { return tickets; }
        public int getProductosDistintos() { return productos.size(); }
        public double getTotal() { return total; }
        public double getGanancia() { return ganancia; }
    }

    /**
     * Agrupa items por día. Todas las fechas de {@code fechas} aparecen en el resultado, aunque no
     * tengan ventas: un día cerrado sin ventas también se guarda, para no volver a consultarlo.
     * Los items de tickets anulados no cuentan.
     */
    public static Map<String, Dia> porDia(Collection<String> fechas, List<Item> items, Set<String> ticketsAnulados) {
        Map<String, Map<String, Producto>> productosPorDia = new TreeMap<>();
        Map<String, Set<String>> ticketsPorDia = new TreeMap<>();
        for (String f : fechas) {
            productosPorDia.put(f, new LinkedHashMap<>());
            ticketsPorDia.put(f, new HashSet<>());
        }

        for (Item it : items) {
            if (it.sku == null || it.fecha == null) continue;
            if (it.ticketId != null && ticketsAnulados.contains(it.ticketId)) continue;
            Map<String, Producto> productos = productosPorDia.get(it.fecha);
            if (productos == null) continue; // fuera del rango pedido

            Producto p = productos.get(it.sku);
            if (p == null) {
                productos.put(it.sku, new Producto(it.sku, it.nombre, it.cantidad, it.subtotal, it.gananciaVendedor));
            } else {
                p.sumar(it.cantidad, it.subtotal, it.gananciaVendedor);
            }
            if (it.ticketId != null) ticketsPorDia.get(it.fecha).add(it.ticketId);
        }

        Map<String, Dia> dias = new TreeMap<>();
        for (String f : productosPorDia.keySet()) {
            dias.put(f, new Dia(f, ticketsPorDia.get(f).size(), productosPorDia.get(f)));
        }
        return dias;
    }

    /**
     * Junta varios días en un período y unifica los productos fusionados con el que se quedó
     * (siguiendo la cadena de fusionado_en). Se hace aquí y no al guardar el día, porque una
     * fusión puede ocurrir después de que el día quedó en la caché.
     */
    public static Periodo combinar(Collection<Dia> dias, Function<String, String> fusionadoEn) {
        Map<String, Producto> porDestino = new LinkedHashMap<>();
        Set<String> conNombreDefinitivo = new HashSet<>();
        long tickets = 0;

        for (Dia d : dias) {
            tickets += d.tickets;
            for (Producto p : d.productos.values()) {
                String destino = CadenaFusion.destino(p.sku, fusionadoEn);
                Producto acumulado = porDestino.get(destino);
                if (acumulado == null) {
                    porDestino.put(destino, new Producto(destino, p.nombre, p.unidades, p.total, p.ganancia));
                    if (p.sku.equals(destino)) conNombreDefinitivo.add(destino);
                } else {
                    acumulado.sumar(p.unidades, p.total, p.ganancia);
                    // El nombre que se muestra es el del producto que se quedó, si se vendió
                    if (!conNombreDefinitivo.contains(destino) && p.sku.equals(destino)) {
                        acumulado.nombre = p.nombre;
                        conNombreDefinitivo.add(destino);
                    }
                }
            }
        }

        List<Producto> lista = new ArrayList<>(porDestino.values());
        lista.sort((a, b) -> {
            int porUnidades = Long.compare(b.unidades, a.unidades);
            return porUnidades != 0 ? porUnidades : Double.compare(b.total, a.total);
        });

        long articulos = 0;
        double total = 0, ganancia = 0;
        for (Producto p : lista) {
            articulos += p.unidades;
            total += p.total;
            ganancia += p.ganancia;
        }
        return new Periodo(lista, articulos, tickets, redondear(total), redondear(ganancia));
    }

    static double redondear(double valor) {
        return Math.round(valor * 100.0) / 100.0;
    }
}
