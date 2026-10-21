package com.nexbytes.wpfacturaciondemo.vendedor;

import com.nexbytes.wpfacturaciondemo.vendedor.ReglasVenta.EstadoCobro;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ReglasVentaTest {

    // --- sumarPorProducto ---

    @Test public void dosLineasDelMismoProductoSumanSusCantidades() {
        Map<String, Long> suma = sumar(
                new ItemTicket("aud", "Audífonos", 5, 2),
                new ItemTicket("aud", "Audífonos", 6, 3));

        assertEquals(1, suma.size());
        assertEquals(Long.valueOf(5), suma.get("aud"));
    }

    @Test public void productosDistintosQuedanSeparadosYEnOrdenDeAparicion() {
        Map<String, Long> suma = sumar(
                new ItemTicket("b", "B", 1, 1),
                new ItemTicket("a", "A", 1, 4),
                new ItemTicket("b", "B", 1, 2));

        assertEquals(Arrays.asList("b", "a"), new ArrayList<>(suma.keySet()));
        assertEquals(Long.valueOf(3), suma.get("b"));
        assertEquals(Long.valueOf(4), suma.get("a"));
    }

    @Test public void idsQueSoloDifierenEnCerosSonProductosDistintos() {
        Map<String, Long> suma = sumar(
                new ItemTicket("01", "Uno", 1, 1),
                new ItemTicket("1", "Otro", 1, 1));

        assertEquals(2, suma.size());
    }

    @Test public void lineasSinProductoSeIgnoran() {
        Map<String, Long> suma = sumar(
                new ItemTicket(null, "?", 1, 7),
                new ItemTicket("a", "A", 1, 1));

        assertEquals(Collections.singletonList("a"), new ArrayList<>(suma.keySet()));
    }

    @Test public void listaVaciaDaMapaVacio() {
        assertTrue(sumar().isEmpty());
    }

    // --- estadoCobro ---

    @Test public void procesandoBloqueaAunqueElTicketSeaValido() {
        EstadoCobro e = ReglasVenta.estadoCobro(false, true, true);
        assertEquals(EstadoCobro.PROCESANDO, e);
        assertFalse(e.habilitado());
    }

    @Test public void procesandoGanaSobreTicketVacioOPreciosInvalidos() {
        assertEquals(EstadoCobro.PROCESANDO, ReglasVenta.estadoCobro(true, true, true));
        assertEquals(EstadoCobro.PROCESANDO, ReglasVenta.estadoCobro(false, false, true));
    }

    @Test public void ticketVacioNoSePuedeCobrar() {
        EstadoCobro e = ReglasVenta.estadoCobro(true, true, false);
        assertEquals(EstadoCobro.VACIO, e);
        assertFalse(e.habilitado());
    }

    @Test public void preciosInvalidosNoSePuedenCobrar() {
        EstadoCobro e = ReglasVenta.estadoCobro(false, false, false);
        assertEquals(EstadoCobro.PRECIOS_INVALIDOS, e);
        assertFalse(e.habilitado());
    }

    @Test public void ticketValidoSinVentaEnCursoSePuedeCobrar() {
        EstadoCobro e = ReglasVenta.estadoCobro(false, true, false);
        assertEquals(EstadoCobro.LISTO, e);
        assertTrue(e.habilitado());
    }

    // --- idItem ---

    @Test public void idItemEsFijoYOrdenaComoTexto() {
        assertEquals("000", ReglasVenta.idItem(0));
        assertEquals("012", ReglasVenta.idItem(12));
        List<String> ids = Arrays.asList(ReglasVenta.idItem(10), ReglasVenta.idItem(2), ReglasVenta.idItem(1));
        Collections.sort(ids);
        assertEquals(Arrays.asList("001", "002", "010"), ids);
    }

    private static Map<String, Long> sumar(ItemTicket... items) {
        return ReglasVenta.sumarPorProducto(Arrays.asList(items),
                ItemTicket::getProductoId, ItemTicket::getCantidad);
    }
}
