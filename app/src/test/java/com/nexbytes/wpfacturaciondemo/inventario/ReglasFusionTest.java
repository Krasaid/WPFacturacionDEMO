package com.nexbytes.wpfacturaciondemo.inventario;

import com.nexbytes.wpfacturaciondemo.inventario.ReglasFusion.Eleccion;
import com.nexbytes.wpfacturaciondemo.inventario.ReglasFusion.ResultadoCarrito;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ReglasFusionTest {

    private static final double DELTA = 0.0001;

    // --- el que se queda no está en el carrito ---

    @Test public void siNoEstaYElPrecioEsIgualSeCreaSinPreguntar() {
        ResultadoCarrito r = ReglasFusion.resolverCarrito(false, 0, 0, 0, 4, 12, 6, 12, 7, null);

        assertFalse(r.requiereEleccion());
        assertTrue(r.isCreaDocumento());
        assertEquals(12, r.getPrecioBase(), DELTA);
        assertEquals(7, r.getPrecioCompra(), DELTA);
        assertEquals(0, r.getAntes());
        assertEquals(4, r.getDespues());
    }

    @Test public void siNoEstaConPrecioIgualYSinCostoEnElInventarioUsaElCostoDelDuplicado() {
        ResultadoCarrito r = ReglasFusion.resolverCarrito(false, 0, 0, 0, 4, 12, 6, 12, 0, null);

        assertEquals(6, r.getPrecioCompra(), DELTA);
    }

    @Test public void siNoEstaYElPrecioDelInventarioEsDistintoPideEleccion() {
        ResultadoCarrito r = ReglasFusion.resolverCarrito(false, 0, 0, 0, 4, 10, 6, 12, 7, null);

        assertTrue(r.requiereEleccion());
        assertTrue(r.isCreaDocumento());
    }

    @Test public void siNoEstaYMantieneElPrecioDelCarritoConservaBaseYCostoDelCarrito() {
        ResultadoCarrito r = ReglasFusion.resolverCarrito(false, 0, 0, 0, 4, 10, 6, 12, 7, Eleccion.duplicado(10));

        assertFalse(r.requiereEleccion());
        assertTrue(r.isCreaDocumento());
        assertEquals(10, r.getPrecioBase(), DELTA);
        assertEquals(6, r.getPrecioCompra(), DELTA);
        assertEquals(4, r.getDespues());
    }

    @Test public void siNoEstaYEligeElPrecioDelInventarioTomaBaseYCostoDelInventario() {
        ResultadoCarrito r = ReglasFusion.resolverCarrito(false, 0, 0, 0, 4, 10, 6, 12, 7, Eleccion.seQueda(12));

        assertFalse(r.requiereEleccion());
        assertEquals(12, r.getPrecioBase(), DELTA);
        assertEquals(7, r.getPrecioCompra(), DELTA);
    }

    @Test public void siNoEstaYElInventarioCambioDesdeQueSePreguntoVuelveAPreguntar() {
        // Se mostró $12 del inventario, pero ahora está a $13
        assertTrue(ReglasFusion.resolverCarrito(false, 0, 0, 0, 4, 10, 6, 13, 7, Eleccion.seQueda(12))
                .requiereEleccion());
    }

    @Test public void siNoEstaYElDuplicadoNoTieneUnidadesNoPregunta() {
        ResultadoCarrito r = ReglasFusion.resolverCarrito(false, 0, 0, 0, 0, 10, 6, 12, 7, null);

        assertFalse(r.requiereEleccion());
        assertEquals(12, r.getPrecioBase(), DELTA);
    }

    // --- los dos están en el carrito ---

    @Test public void mismoPrecioSumaUnidadesSinPreguntar() {
        ResultadoCarrito r = ReglasFusion.resolverCarrito(true, 3, 10, 6, 4, 10, 5, 12, 7, null);

        assertFalse(r.requiereEleccion());
        assertFalse(r.isCreaDocumento());
        assertEquals(10, r.getPrecioBase(), DELTA);
        assertEquals(6, r.getPrecioCompra(), DELTA);
        assertEquals(3, r.getAntes());
        assertEquals(7, r.getDespues());
    }

    @Test public void mismoPrecioRellenaElCostoSiFalta() {
        ResultadoCarrito r = ReglasFusion.resolverCarrito(true, 3, 10, 0, 4, 10, 5, 12, 7, null);

        assertEquals(5, r.getPrecioCompra(), DELTA);
    }

    @Test public void precioDistintoSinEleccionPideEleccion() {
        ResultadoCarrito r = ReglasFusion.resolverCarrito(true, 3, 10, 6, 4, 12, 7, 10, 6, null);

        assertTrue(r.requiereEleccion());
    }

    @Test public void eligeElPrecioDelQueSeQueda() {
        ResultadoCarrito r = ReglasFusion.resolverCarrito(true, 3, 10, 6, 4, 12, 7, 10, 6, Eleccion.seQueda(10));

        assertFalse(r.requiereEleccion());
        assertEquals(10, r.getPrecioBase(), DELTA);
        assertEquals(6, r.getPrecioCompra(), DELTA);
        assertEquals(7, r.getDespues());
    }

    @Test public void eligeElPrecioDelDuplicadoConSuCosto() {
        ResultadoCarrito r = ReglasFusion.resolverCarrito(true, 3, 10, 6, 4, 12, 7, 10, 6, Eleccion.duplicado(12));

        assertFalse(r.requiereEleccion());
        assertEquals(12, r.getPrecioBase(), DELTA);
        assertEquals(7, r.getPrecioCompra(), DELTA);
    }

    @Test public void siElPrecioCambioDesdeQueSePreguntoVuelveAPreguntar() {
        // Se mostró $12 del duplicado, pero ahora está a $13
        assertTrue(ReglasFusion.resolverCarrito(true, 3, 10, 6, 4, 13, 7, 10, 6, Eleccion.duplicado(12))
                .requiereEleccion());
        // Se mostró $10 del que se queda, pero ahora está a $11
        assertTrue(ReglasFusion.resolverCarrito(true, 3, 11, 6, 4, 13, 7, 10, 6, Eleccion.seQueda(10))
                .requiereEleccion());
    }

    @Test public void duplicadoSinUnidadesNoPideEleccionAunqueElPrecioDifiera() {
        ResultadoCarrito r = ReglasFusion.resolverCarrito(true, 3, 10, 6, 0, 12, 7, 10, 6, null);

        assertFalse(r.requiereEleccion());
        assertEquals(10, r.getPrecioBase(), DELTA);
        assertEquals(3, r.getDespues());
    }
}
