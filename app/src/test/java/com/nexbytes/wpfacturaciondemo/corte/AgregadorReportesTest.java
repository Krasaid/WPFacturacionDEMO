package com.nexbytes.wpfacturaciondemo.corte;

import com.nexbytes.wpfacturaciondemo.corte.AgregadorReportes.ItemFila;
import com.nexbytes.wpfacturaciondemo.corte.AgregadorReportes.PorVendedor;
import com.nexbytes.wpfacturaciondemo.corte.AgregadorReportes.VentaFila;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class AgregadorReportesTest {

    private static final double DELTA = 0.0001;

    // --- porVendedor ---

    @Test public void ventaAnuladaNoSumaAlVendedorNiAlTotalGeneral() {
        PorVendedor r = AgregadorReportes.porVendedor(Arrays.asList(
                venta("v1", "Ana", false, 10, 4, 6),
                venta("v1", "Ana", true, 100, 40, 60),
                venta("v2", "Beto", false, 20, 8, 12)));

        assertEquals(30, r.getTotalGeneral(), DELTA);
        ResumenVendedor ana = porId(r.getVendedores(), "v1");
        assertEquals(10, ana.getTotalVendido(), DELTA);
        assertEquals(4, ana.getGananciaEmpresa(), DELTA);
        assertEquals(6, ana.getGananciaVendedor(), DELTA);
        assertEquals(1, ana.getCantidadVentas());
    }

    @Test public void vendedorConTodasSusVentasAnuladasNoApareceEnLaLista() {
        PorVendedor r = AgregadorReportes.porVendedor(Arrays.asList(
                venta("v1", "Ana", true, 50, 20, 30),
                venta("v2", "Beto", false, 20, 8, 12)));

        assertEquals(1, r.getVendedores().size());
        assertNull(porId(r.getVendedores(), "v1"));
        assertEquals(20, r.getTotalGeneral(), DELTA);
    }

    @Test public void soloAnuladasDejaListaVaciaYTotalCero() {
        PorVendedor r = AgregadorReportes.porVendedor(Collections.singletonList(
                venta("v1", "Ana", true, 50, 20, 30)));

        assertTrue(r.getVendedores().isEmpty());
        assertEquals(0, r.getTotalGeneral(), DELTA);
    }

    @Test public void ventaSinVendedorSeIgnora() {
        PorVendedor r = AgregadorReportes.porVendedor(Collections.singletonList(
                venta(null, "Nadie", false, 50, 20, 30)));

        assertTrue(r.getVendedores().isEmpty());
        assertEquals(0, r.getTotalGeneral(), DELTA);
    }

    @Test public void ordenaPorMayorVentaPrimero() {
        PorVendedor r = AgregadorReportes.porVendedor(Arrays.asList(
                venta("v1", "Ana", false, 10, 0, 0),
                venta("v2", "Beto", false, 30, 0, 0),
                venta("v3", "Cris", false, 20, 0, 0)));

        assertEquals("v2", r.getVendedores().get(0).getVendedorId());
        assertEquals("v3", r.getVendedores().get(1).getVendedorId());
        assertEquals("v1", r.getVendedores().get(2).getVendedorId());
    }

    // --- productosVendidos ---

    @Test public void itemDeTicketAnuladoSeOmite() {
        List<ProductoVendido> r = AgregadorReportes.productosVendidos(Arrays.asList(
                item("t1", "A", "Cable", 2, 10, 4, 6),
                item("t2", "A", "Cable", 5, 25, 10, 15)),
                setDe("t2"));

        ProductoVendido a = porSku(r, "A");
        assertEquals(2, a.getUnidadesVendidas());
        assertEquals(10, a.getTotalRecaudado(), DELTA);
        assertEquals(4, a.getGananciaEmpresa(), DELTA);
        assertEquals(6, a.getGananciaVendedor(), DELTA);
        assertEquals(1, a.getVecesEnTickets());
    }

    @Test public void productoSoloVendidoEnTicketsAnuladosNoApareceEnElReporte() {
        List<ProductoVendido> r = AgregadorReportes.productosVendidos(Arrays.asList(
                item("t1", "A", "Cable", 1, 5, 2, 3),
                item("t2", "B", "Cargador", 1, 8, 3, 5)),
                setDe("t2"));

        assertEquals(1, r.size());
        assertNull(porSku(r, "B"));
    }

    @Test public void sinTicketsAnuladosAgrupaPorSku() {
        List<ProductoVendido> r = AgregadorReportes.productosVendidos(Arrays.asList(
                item("t1", "A", "Cable", 1, 5, 2, 3),
                item("t2", "A", "Cable", 2, 10, 4, 6),
                item("t2", "B", "Cargador", 1, 8, 3, 5)),
                Collections.<String>emptySet());

        assertEquals(2, r.size());
        assertEquals(3, porSku(r, "A").getUnidadesVendidas());
        assertEquals(2, porSku(r, "A").getVecesEnTickets());
        assertEquals(1, porSku(r, "B").getUnidadesVendidas());
    }

    @Test public void nombreSaleDelPrimerItemNoAnulado() {
        List<ProductoVendido> r = AgregadorReportes.productosVendidos(Arrays.asList(
                item("t1", "A", "Nombre del anulado", 1, 5, 2, 3),
                item("t2", "A", "Nombre vigente", 1, 5, 2, 3)),
                setDe("t1"));

        assertEquals("Nombre vigente", porSku(r, "A").getNombre());
    }

    @Test public void itemSinSkuSeIgnoraYSinTicketSeConserva() {
        List<ProductoVendido> r = AgregadorReportes.productosVendidos(Arrays.asList(
                item("t1", null, "Sin sku", 1, 5, 2, 3),
                item(null, "A", "Cable", 1, 5, 2, 3)),
                setDe("t1"));

        assertEquals(1, r.size());
        assertEquals(1, porSku(r, "A").getUnidadesVendidas());
    }

    // --- primerosSinAnulados (top ganancia extra) ---

    @Test public void topDescartaItemsDeTicketsAnuladosYConservaElOrden() {
        List<String[]> items = Arrays.asList(
                fila("t1", "a"), fila("t2", "b"), fila("t3", "c"), fila("t1", "d"));

        List<String[]> top = AgregadorReportes.primerosSinAnulados(items, f -> f[0], setDe("t2"), 10);

        assertEquals(Arrays.asList("a", "c", "d"), nombres(top));
    }

    @Test public void topCuentaElLimiteSoloConItemsNoAnulados() {
        List<String[]> items = Arrays.asList(
                fila("anul", "a"), fila("t1", "b"), fila("anul", "c"), fila("t2", "d"), fila("t3", "e"));

        List<String[]> top = AgregadorReportes.primerosSinAnulados(items, f -> f[0], setDe("anul"), 2);

        assertEquals(Arrays.asList("b", "d"), nombres(top));
    }

    @Test public void topConservaItemsSinTicketYDevuelveVacioConLimiteCero() {
        List<String[]> items = Arrays.asList(fila(null, "a"), fila("anul", "b"));

        assertEquals(Collections.singletonList("a"),
                nombres(AgregadorReportes.primerosSinAnulados(items, f -> f[0], setDe("anul"), 5)));
        assertTrue(AgregadorReportes.primerosSinAnulados(items, f -> f[0], setDe(), 0).isEmpty());
    }

    // --- ayudas ---

    private static String[] fila(String ticketId, String nombre) {
        return new String[] { ticketId, nombre };
    }

    private static List<String> nombres(List<String[]> filas) {
        List<String> r = new java.util.ArrayList<>();
        for (String[] f : filas) r.add(f[1]);
        return r;
    }

    private static VentaFila venta(String vendedorId, String nombre, boolean anulada,
                                   double total, double gEmpresa, double gVendedor) {
        return new VentaFila(vendedorId, nombre, anulada, total, gEmpresa, gVendedor);
    }

    private static ItemFila item(String ticketId, String sku, String nombre, int cantidad,
                                 double subtotal, double gEmpresa, double gVendedor) {
        return new ItemFila(ticketId, sku, nombre, cantidad, subtotal, gEmpresa, gVendedor);
    }

    private static java.util.Set<String> setDe(String... ids) {
        return new HashSet<>(Arrays.asList(ids));
    }

    private static ResumenVendedor porId(List<ResumenVendedor> lista, String id) {
        Map<String, ResumenVendedor> mapa = new HashMap<>();
        for (ResumenVendedor rv : lista) mapa.put(rv.getVendedorId(), rv);
        return mapa.get(id);
    }

    private static ProductoVendido porSku(List<ProductoVendido> lista, String sku) {
        for (ProductoVendido p : lista) if (p.getSku().equals(sku)) return p;
        return null;
    }
}
