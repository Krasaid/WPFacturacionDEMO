package com.nexbytes.wpfacturaciondemo.corte;

import com.nexbytes.wpfacturaciondemo.inventario.CadenaFusion;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/** Agregaciones de los reportes de corte sin acceso a Firestore, para poder probarlas en JVM. */
public final class AgregadorReportes {

    private AgregadorReportes() { }

    /** Datos de un ticket (documento de ventas) que el reporte por vendedor necesita. */
    public static final class VentaFila {
        final String vendedorId;
        final String vendedorNombre;
        final boolean anulada;
        final double total;
        final double gananciaEmpresa;
        final double gananciaVendedor;

        public VentaFila(String vendedorId, String vendedorNombre, boolean anulada,
                         double total, double gananciaEmpresa, double gananciaVendedor) {
            this.vendedorId = vendedorId;
            this.vendedorNombre = vendedorNombre;
            this.anulada = anulada;
            this.total = total;
            this.gananciaEmpresa = gananciaEmpresa;
            this.gananciaVendedor = gananciaVendedor;
        }
    }

    public static final class PorVendedor {
        private final List<ResumenVendedor> vendedores;
        private final double totalGeneral;

        PorVendedor(List<ResumenVendedor> vendedores, double totalGeneral) {
            this.vendedores = vendedores;
            this.totalGeneral = totalGeneral;
        }

        public List<ResumenVendedor> getVendedores() { return vendedores; }
        public double getTotalGeneral() { return totalGeneral; }
    }

    /** Ventas por vendedor, mayor venta primero. Las ventas anuladas no se acumulan en ningún total. */
    public static PorVendedor porVendedor(List<VentaFila> ventas) {
        Map<String, ResumenVendedor> mapa = new HashMap<>();
        double totalGeneral = 0;

        for (VentaFila v : ventas) {
            if (v.anulada || v.vendedorId == null) continue;

            ResumenVendedor rv = mapa.get(v.vendedorId);
            if (rv == null) {
                rv = new ResumenVendedor(v.vendedorId, v.vendedorNombre);
                mapa.put(v.vendedorId, rv);
            }
            rv.acumular(v.total, v.gananciaEmpresa, v.gananciaVendedor);
            totalGeneral += v.total;
        }

        List<ResumenVendedor> lista = new ArrayList<>(mapa.values());
        lista.sort((a, b) -> Double.compare(b.getTotalVendido(), a.getTotalVendido()));
        return new PorVendedor(lista, totalGeneral);
    }

    /** Datos de un item de venta (ventas/{id}/items) que el reporte de productos necesita. */
    public static final class ItemFila {
        final String ticketId;
        final String sku;
        final String nombre;
        final int cantidad;
        final double subtotal;
        final double gananciaEmpresa;
        final double gananciaVendedor;

        public ItemFila(String ticketId, String sku, String nombre, int cantidad,
                        double subtotal, double gananciaEmpresa, double gananciaVendedor) {
            this.ticketId = ticketId;
            this.sku = sku;
            this.nombre = nombre;
            this.cantidad = cantidad;
            this.subtotal = subtotal;
            this.gananciaEmpresa = gananciaEmpresa;
            this.gananciaVendedor = gananciaVendedor;
        }
    }

    /**
     * Productos vendidos por SKU, sin orden. Los items no llevan el campo anulada, así que se omiten
     * los que pertenecen a un ticket de {@code ticketsAnulados}.
     */
    public static List<ProductoVendido> productosVendidos(List<ItemFila> items, Set<String> ticketsAnulados) {
        return productosVendidos(items, ticketsAnulados, Collections.emptyMap(), Collections.emptyMap());
    }

    /**
     * Igual, pero las ventas de un producto fusionado se suman a las del que se quedó, siguiendo la
     * cadena de fusionado_en (A → B → C suma todo en C). Un producto reactivado ya no tiene
     * fusionado_en y se reporta por separado.
     *
     * @param fusionadoEn sku -> sku con el que se fusionó, solo de los productos fusionados
     * @param nombres sku -> nombre actual en inventario_maestro de los productos que se quedaron;
     *                si falta, se usa el nombre de un item del propio producto, o el del primero
     */
    public static List<ProductoVendido> productosVendidos(List<ItemFila> items, Set<String> ticketsAnulados,
                                                          Map<String, String> fusionadoEn,
                                                          Map<String, String> nombres) {
        Map<String, ProductoVendido> mapa = new HashMap<>();
        Set<String> conNombreDefinitivo = new HashSet<>();

        for (ItemFila it : items) {
            if (it.sku == null) continue;
            if (it.ticketId != null && ticketsAnulados.contains(it.ticketId)) continue;

            String destino = CadenaFusion.destino(it.sku, fusionadoEn::get);
            ProductoVendido pv = mapa.get(destino);
            if (pv == null) {
                String nombre = nombres.get(destino);
                pv = new ProductoVendido(destino, nombre != null ? nombre : it.nombre);
                mapa.put(destino, pv);
                if (nombre != null || it.sku.equals(destino)) conNombreDefinitivo.add(destino);
            } else if (!conNombreDefinitivo.contains(destino) && it.sku.equals(destino)) {
                pv.setNombre(it.nombre);
                conNombreDefinitivo.add(destino);
            }
            pv.acumular(it.cantidad, it.subtotal, it.gananciaEmpresa, it.gananciaVendedor);
        }
        return new ArrayList<>(mapa.values());
    }

    /** Productos que se quedaron (al final de la cadena) de los skus vendidos que fueron fusionados. */
    public static Set<String> destinosDeFusion(List<ItemFila> items, Map<String, String> fusionadoEn) {
        Set<String> destinos = new HashSet<>();
        for (ItemFila it : items) {
            if (it.sku == null || !fusionadoEn.containsKey(it.sku)) continue;
            destinos.add(CadenaFusion.destino(it.sku, fusionadoEn::get));
        }
        return destinos;
    }

    /**
     * Los primeros {@code limite} items (en el orden recibido) cuyo ticket no está anulado.
     * Los items sin ticket conocido se conservan, igual que en {@link #productosVendidos}.
     */
    public static <T> List<T> primerosSinAnulados(List<T> items, Function<T, String> ticketDe,
                                                  Set<String> ticketsAnulados, int limite) {
        List<T> resultado = new ArrayList<>();
        for (T item : items) {
            if (resultado.size() >= limite) break;
            String ticketId = ticketDe.apply(item);
            if (ticketId != null && ticketsAnulados.contains(ticketId)) continue;
            resultado.add(item);
        }
        return resultado;
    }
}
