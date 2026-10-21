package com.nexbytes.wpfacturaciondemo.inventario;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

public class MovimientoStockTest {

    // --- cantidadConSigno ---

    @Test public void ventaYRetiroRestanDelCarrito() {
        assertEquals(-5, MovimientoStock.cantidadConSigno(MovimientoStock.VENTA, 5));
        assertEquals(-3, MovimientoStock.cantidadConSigno(MovimientoStock.RETIRO, 3));
    }

    @Test public void envioAnulacionYFusionSumanAlCarrito() {
        assertEquals(10, MovimientoStock.cantidadConSigno(MovimientoStock.ENVIO, 10));
        assertEquals(4, MovimientoStock.cantidadConSigno(MovimientoStock.ANULACION, 4));
        assertEquals(6, MovimientoStock.cantidadConSigno(MovimientoStock.FUSION, 6));
    }

    @Test public void idDeFusionEsFijoPorOperacionYCarrito() {
        assertEquals("op1_fusion_c1", MovimientoStock.idFusion("op1", "c1"));
        assertNotEquals(MovimientoStock.idFusion("op1", "c1"), MovimientoStock.idFusion("op1", "c2"));
    }

    @Test public void idDeBajaEsFijoPorOperacionYCarrito() {
        assertEquals("op1_baja_c1", MovimientoStock.idBaja("op1", "c1"));
        assertNotEquals(MovimientoStock.idBaja("op1", "c1"), MovimientoStock.idFusion("op1", "c1"));
    }

    @Test public void retiroDeCeroUnidadesNoTieneSigno() {
        assertEquals(0, MovimientoStock.cantidadConSigno(MovimientoStock.RETIRO, 0));
    }

    // --- ids fijos ---

    @Test public void idDeVentaEsElMismoEnCadaReintento() {
        assertEquals(MovimientoStock.idVenta("abc", 1), MovimientoStock.idVenta("abc", 1));
        assertEquals("abc_venta_001", MovimientoStock.idVenta("abc", 1));
    }

    @Test public void idsDistintosPorProductoYPorTipo() {
        assertNotEquals(MovimientoStock.idVenta("abc", 0), MovimientoStock.idVenta("abc", 1));
        assertNotEquals(MovimientoStock.idVenta("abc", 0), MovimientoStock.idAnulacion("abc", 0));
        assertEquals("abc_anulacion_000", MovimientoStock.idAnulacion("abc", 0));
    }
}
