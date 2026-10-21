package com.nexbytes.wpfacturaciondemo.misarticulos;

import com.nexbytes.wpfacturaciondemo.misarticulos.ResumenArticulos.Dia;
import com.nexbytes.wpfacturaciondemo.misarticulos.ResumenArticulos.Item;
import com.nexbytes.wpfacturaciondemo.misarticulos.ResumenArticulos.Periodo;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class ResumenArticulosTest {

    private static final double DELTA = 0.0001;

    // --- porDia ---

    @Test public void agrupaPorDiaYProductoSinLasAnuladas() {
        Map<String, Dia> dias = ResumenArticulos.porDia(Arrays.asList("2026-10-01", "2026-10-02"), Arrays.asList(
                item("t1", "aud", "Audífonos", "2026-10-01", 2, 20, 6),
                item("t2", "aud", "Audífonos", "2026-10-01", 1, 10, 3),
                item("anul", "aud", "Audífonos", "2026-10-01", 5, 50, 15),
                item("t3", "cab", "Cable", "2026-10-02", 1, 5, 1)),
                set("anul"));

        Dia d1 = dias.get("2026-10-01");
        assertEquals(2, d1.getTickets());
        assertEquals(1, d1.getProductos().size());
        ResumenArticulos.Producto aud = d1.getProductos().iterator().next();
        assertEquals(3, aud.getUnidades());
        assertEquals(30, aud.getTotal(), DELTA);
        assertEquals(9, aud.getGanancia(), DELTA);
        assertEquals(1, dias.get("2026-10-02").getTickets());
    }

    @Test public void losDiasSinVentasTambienAparecen() {
        Map<String, Dia> dias = ResumenArticulos.porDia(Arrays.asList("2026-10-01", "2026-10-02"),
                Collections.emptyList(), set());

        assertEquals(2, dias.size());
        assertTrue(dias.get("2026-10-01").getProductos().isEmpty());
        assertEquals(0, dias.get("2026-10-02").getTickets());
    }

    @Test public void itemsFueraDelRangoNoCuentan() {
        Map<String, Dia> dias = ResumenArticulos.porDia(Collections.singletonList("2026-10-01"),
                Collections.singletonList(item("t1", "aud", "A", "2026-09-30", 1, 10, 3)), set());

        assertTrue(dias.get("2026-10-01").getProductos().isEmpty());
    }

    // --- combinar ---

    @Test public void combinaDiasYOrdenaPorUnidades() {
        Map<String, Dia> dias = ResumenArticulos.porDia(Arrays.asList("2026-10-01", "2026-10-02"), Arrays.asList(
                item("t1", "cab", "Cable", "2026-10-01", 1, 5, 1),
                item("t2", "aud", "Audífonos", "2026-10-01", 2, 20, 6),
                item("t3", "aud", "Audífonos", "2026-10-02", 3, 30, 9)),
                set());

        Periodo p = ResumenArticulos.combinar(dias.values(), sinFusiones());

        assertEquals(2, p.getProductosDistintos());
        assertEquals("aud", p.getProductos().get(0).getSku());
        assertEquals(5, p.getProductos().get(0).getUnidades());
        assertEquals(6, p.getArticulos());
        assertEquals(3, p.getTickets());
        assertEquals(55, p.getTotal(), DELTA);
        assertEquals(16, p.getGanancia(), DELTA);
    }

    @Test public void losTotalesCoincidenConElCorteDelVendedor() {
        // Dos tickets: total_ticket 10.10 y 20.20; ganancia_vendedor_total 1.11 y 2.22
        Map<String, Dia> dias = ResumenArticulos.porDia(Collections.singletonList("2026-10-01"), Arrays.asList(
                item("t1", "a", "A", "2026-10-01", 1, 5.05, 0.55),
                item("t1", "b", "B", "2026-10-01", 1, 5.05, 0.56),
                item("t2", "a", "A", "2026-10-01", 2, 20.20, 2.22)),
                set());

        Periodo p = ResumenArticulos.combinar(dias.values(), sinFusiones());

        assertEquals(30.30, p.getTotal(), DELTA);
        assertEquals(3.33, p.getGanancia(), DELTA);
        assertEquals(2, p.getTickets());
    }

    @Test public void productoFusionadoSeSumaAlQueSeQuedoAunqueElDiaYaEstuvieraGuardado() {
        Map<String, Dia> dias = ResumenArticulos.porDia(Collections.singletonList("2026-10-01"), Arrays.asList(
                item("t1", "dup", "Nombre viejo", "2026-10-01", 2, 20, 6),
                item("t2", "keep", "Nombre bueno", "2026-10-01", 1, 10, 3)),
                set());
        Map<String, String> fusiones = new HashMap<>();
        fusiones.put("dup", "keep");

        Periodo p = ResumenArticulos.combinar(dias.values(), fusiones::get);

        assertEquals(1, p.getProductosDistintos());
        assertEquals("keep", p.getProductos().get(0).getSku());
        assertEquals("Nombre bueno", p.getProductos().get(0).getNombre());
        assertEquals(3, p.getProductos().get(0).getUnidades());
    }

    @Test public void periodoVacio() {
        Periodo p = ResumenArticulos.combinar(Collections.emptyList(), sinFusiones());

        assertEquals(0, p.getArticulos());
        assertEquals(0, p.getTickets());
        assertEquals(0, p.getTotal(), DELTA);
        assertTrue(p.getProductos().isEmpty());
    }

    // --- ayudas ---

    private static Item item(String ticket, String sku, String nombre, String fecha,
                             long cantidad, double subtotal, double ganancia) {
        return new Item(ticket, sku, nombre, fecha, cantidad, subtotal, ganancia);
    }

    private static java.util.Set<String> set(String... ids) {
        return new HashSet<>(Arrays.asList(ids));
    }

    private static java.util.function.Function<String, String> sinFusiones() {
        return id -> null;
    }
}
