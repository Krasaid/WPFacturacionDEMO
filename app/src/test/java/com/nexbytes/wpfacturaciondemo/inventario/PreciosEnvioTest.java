package com.nexbytes.wpfacturaciondemo.inventario;

import com.nexbytes.wpfacturaciondemo.inventario.PreciosEnvio.Decision;
import com.nexbytes.wpfacturaciondemo.inventario.PreciosEnvio.Resultado;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PreciosEnvioTest {

    private static final double DELTA = 0.0001;

    // --- producto nuevo en el carrito ---

    @Test public void productoNuevoEnElCarritoTomaLosPreciosDelInventario() {
        Resultado r = PreciosEnvio.resolver(false, 0, 0, 0, 12.5, 8, null);

        assertFalse(r.requiereDecision());
        assertEquals(12.5, r.getPrecioBase(), DELTA);
        assertEquals(8, r.getPrecioCompra(), DELTA);
        assertFalse(r.isPrecioCambiado());
    }

    // --- carrito con unidades ---

    @Test public void mismoPrecioNoPreguntaYConservaElCostoDelCarrito() {
        Resultado r = PreciosEnvio.resolver(true, 5, 10, 6, 10, 7, null);

        assertFalse(r.requiereDecision());
        assertEquals(10, r.getPrecioBase(), DELTA);
        assertEquals(6, r.getPrecioCompra(), DELTA);
        assertFalse(r.isPrecioCambiado());
    }

    @Test public void mismoPrecioRellenaElCostoSiElCarritoNoLoTiene() {
        Resultado r = PreciosEnvio.resolver(true, 5, 10, 0, 10, 7, null);

        assertEquals(7, r.getPrecioCompra(), DELTA);
    }

    @Test public void precioDistintoSinDecisionPideDecision() {
        Resultado r = PreciosEnvio.resolver(true, 5, 10, 6, 12, 7, null);

        assertTrue(r.requiereDecision());
    }

    @Test public void actualizarAlPrecioMostradoTomaAmbosPreciosDelInventario() {
        Resultado r = PreciosEnvio.resolver(true, 5, 10, 6, 12, 7, Decision.actualizarA(12));

        assertFalse(r.requiereDecision());
        assertEquals(12, r.getPrecioBase(), DELTA);
        assertEquals(7, r.getPrecioCompra(), DELTA);
        assertTrue(r.isPrecioCambiado());
    }

    @Test public void actualizarConUnPrecioQueElInventarioYaNoTieneVuelveAPreguntar() {
        // Se mostró "Actualizar a $12", pero mientras tanto el inventario pasó a $13
        Resultado r = PreciosEnvio.resolver(true, 5, 10, 6, 13, 7, Decision.actualizarA(12));

        assertTrue(r.requiereDecision());
        assertFalse(r.isPrecioCambiado());
    }

    @Test public void mantenerConservaAmbosPreciosDelCarrito() {
        Resultado r = PreciosEnvio.resolver(true, 5, 10, 6, 12, 7, Decision.mantener());

        assertFalse(r.requiereDecision());
        assertEquals(10, r.getPrecioBase(), DELTA);
        assertEquals(6, r.getPrecioCompra(), DELTA);
        assertFalse(r.isPrecioCambiado());
    }

    @Test public void decisionSeIgnoraSiLosPreciosYaSonIguales() {
        Resultado r = PreciosEnvio.resolver(true, 5, 10, 6, 10, 7, Decision.actualizarA(10));

        assertFalse(r.requiereDecision());
        assertFalse(r.isPrecioCambiado());
        assertEquals(6, r.getPrecioCompra(), DELTA);
    }

    // --- carrito sin unidades ---

    @Test public void carritoSinUnidadesActualizaElPrecioSinPreguntar() {
        Resultado r = PreciosEnvio.resolver(true, 0, 10, 6, 12, 7, null);

        assertFalse(r.requiereDecision());
        assertEquals(12, r.getPrecioBase(), DELTA);
        assertEquals(7, r.getPrecioCompra(), DELTA);
        assertTrue(r.isPrecioCambiado());
    }

    @Test public void carritoSinUnidadesConMismoPrecioNoMarcaCambio() {
        Resultado r = PreciosEnvio.resolver(true, 0, 10, 6, 10, 7, null);

        assertFalse(r.requiereDecision());
        assertFalse(r.isPrecioCambiado());
        assertEquals(7, r.getPrecioCompra(), DELTA);
    }

    @Test public void carritoSinUnidadesConservaElCostoSiElInventarioNoTiene() {
        Resultado r = PreciosEnvio.resolver(true, 0, 10, 6, 12, 0, null);

        assertEquals(6, r.getPrecioCompra(), DELTA);
    }

    // --- descuento ---

    @Test public void descuentoSoloCambiaSiElCarritoYaTeniaElProductoConOtroValor() {
        assertTrue(PreciosEnvio.cambiaDescuento(true, 10, 15));
        assertFalse(PreciosEnvio.cambiaDescuento(true, 10, 10));
        assertFalse(PreciosEnvio.cambiaDescuento(false, 0, 15));
    }

    // --- mismoPrecio ---

    @Test public void diferenciasMenoresAUnCentavoSonElMismoPrecio() {
        assertTrue(PreciosEnvio.mismoPrecio(10.0, 10.001));
        assertTrue(PreciosEnvio.mismoPrecio(0.1 + 0.2, 0.3));
        assertFalse(PreciosEnvio.mismoPrecio(10.0, 10.01));
    }
}
