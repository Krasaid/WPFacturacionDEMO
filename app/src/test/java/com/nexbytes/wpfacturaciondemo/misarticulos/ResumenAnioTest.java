package com.nexbytes.wpfacturaciondemo.misarticulos;

import com.nexbytes.wpfacturaciondemo.misarticulos.ResumenAnio.Mes;
import com.nexbytes.wpfacturaciondemo.misarticulos.ResumenAnio.Totales;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.assertEquals;

public class ResumenAnioTest {

    private static final double DELTA = 0.0001;

    @Test public void losArticulosDelMesDescuentanLosDeVentasAnuladas() {
        Mes m = ResumenAnio.mes("2026-10", 12, 300.5, 40.25, 50, 7);

        assertEquals(43, m.getArticulos());
        assertEquals(12, m.getTickets());
        assertEquals(300.5, m.getTotal(), DELTA);
        assertEquals(40.25, m.getGanancia(), DELTA);
    }

    @Test public void losArticulosNuncaQuedanNegativos() {
        assertEquals(0, ResumenAnio.mes("2026-10", 0, 0, 0, 2, 5).getArticulos());
    }

    @Test public void totalesDelAnioSumanLosMesesYLosOrdenan() {
        Totales t = ResumenAnio.totales(Arrays.asList(
                ResumenAnio.mes("2026-03", 5, 100.10, 10.01, 20, 0),
                ResumenAnio.mes("2026-01", 3, 50.05, 5.05, 9, 1)));

        assertEquals("2026-01", t.getMeses().get(0).getClave());
        assertEquals(28, t.getArticulos());
        assertEquals(8, t.getTickets());
        assertEquals(150.15, t.getTotal(), DELTA);
        assertEquals(15.06, t.getGanancia(), DELTA);
    }

    @Test public void anioSinMeses() {
        Totales t = ResumenAnio.totales(Collections.emptyList());

        assertEquals(0, t.getArticulos());
        assertEquals(0, t.getTotal(), DELTA);
    }
}
