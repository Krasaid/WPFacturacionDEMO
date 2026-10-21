package com.nexbytes.wpfacturaciondemo.inventario;

import com.nexbytes.wpfacturaciondemo.inventario.PreciosEnvio.Resultado;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PreciosEnvioTest {

    private static final double DELTA = 0.0001;

    @Test public void productoNuevoEnElCarritoTomaLosPreciosDelInventario() {
        Resultado r = PreciosEnvio.resolver(false, 0, 0, 12.5, 8, null);

        assertFalse(r.requiereDecision());
        assertEquals(12.5, r.getPrecioBase(), DELTA);
        assertEquals(8, r.getPrecioCompra(), DELTA);
        assertFalse(r.isPrecioCambiado());
    }

    @Test public void mismoPrecioNoPreguntaYConservaElCostoDelCarrito() {
        Resultado r = PreciosEnvio.resolver(true, 10, 6, 10, 7, null);

        assertFalse(r.requiereDecision());
        assertEquals(10, r.getPrecioBase(), DELTA);
        assertEquals(6, r.getPrecioCompra(), DELTA);
        assertFalse(r.isPrecioCambiado());
    }

    @Test public void mismoPrecioRellenaElCostoSiElCarritoNoLoTiene() {
        Resultado r = PreciosEnvio.resolver(true, 10, 0, 10, 7, null);

        assertEquals(7, r.getPrecioCompra(), DELTA);
    }

    @Test public void precioDistintoSinDecisionPideDecision() {
        Resultado r = PreciosEnvio.resolver(true, 10, 6, 12, 7, null);

        assertTrue(r.requiereDecision());
    }

    @Test public void precioDistintoYActualizarTomaAmbosPreciosDelInventario() {
        Resultado r = PreciosEnvio.resolver(true, 10, 6, 12, 7, true);

        assertFalse(r.requiereDecision());
        assertEquals(12, r.getPrecioBase(), DELTA);
        assertEquals(7, r.getPrecioCompra(), DELTA);
        assertTrue(r.isPrecioCambiado());
    }

    @Test public void precioDistintoYMantenerConservaAmbosPreciosDelCarrito() {
        Resultado r = PreciosEnvio.resolver(true, 10, 6, 12, 7, false);

        assertFalse(r.requiereDecision());
        assertEquals(10, r.getPrecioBase(), DELTA);
        assertEquals(6, r.getPrecioCompra(), DELTA);
        assertFalse(r.isPrecioCambiado());
    }

    @Test public void decisionSeIgnoraSiLosPreciosYaSonIguales() {
        Resultado r = PreciosEnvio.resolver(true, 10, 6, 10, 7, true);

        assertFalse(r.isPrecioCambiado());
        assertEquals(6, r.getPrecioCompra(), DELTA);
    }

    @Test public void diferenciasMenoresAUnCentavoSonElMismoPrecio() {
        assertTrue(PreciosEnvio.mismoPrecio(10.0, 10.001));
        assertTrue(PreciosEnvio.mismoPrecio(0.1 + 0.2, 0.3));
        assertFalse(PreciosEnvio.mismoPrecio(10.0, 10.01));
    }
}
