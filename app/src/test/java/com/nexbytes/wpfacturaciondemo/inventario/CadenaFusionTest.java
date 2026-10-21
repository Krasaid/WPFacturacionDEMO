package com.nexbytes.wpfacturaciondemo.inventario;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class CadenaFusionTest {

    @Test public void productoNoFusionadoEsSuPropioDestino() {
        assertEquals("a", CadenaFusion.destino("a", mapa()::get));
    }

    @Test public void fusionSimpleLlevaAlQueSeQuedo() {
        assertEquals("b", CadenaFusion.destino("a", mapa("a", "b")::get));
    }

    @Test public void fusionesEnCadenaLlevanAlUltimo() {
        Map<String, String> m = mapa("a", "b", "b", "c");
        assertEquals("c", CadenaFusion.destino("a", m::get));
        assertEquals("c", CadenaFusion.destino("b", m::get));
        assertEquals("c", CadenaFusion.destino("c", m::get));
    }

    @Test public void unCicloNoSeQuedaEnBucle() {
        assertEquals("b", CadenaFusion.destino("a", mapa("a", "b", "b", "a")::get));
    }

    @Test public void idNuloDaNulo() {
        assertNull(CadenaFusion.destino(null, mapa()::get));
    }

    private static Map<String, String> mapa(String... pares) {
        Map<String, String> m = new HashMap<>();
        for (int i = 0; i < pares.length; i += 2) m.put(pares[i], pares[i + 1]);
        return m;
    }
}
