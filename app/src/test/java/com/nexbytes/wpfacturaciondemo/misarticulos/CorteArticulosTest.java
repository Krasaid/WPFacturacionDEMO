package com.nexbytes.wpfacturaciondemo.misarticulos;

import com.nexbytes.wpfacturaciondemo.misarticulos.CorteArticulos.Corte;
import com.nexbytes.wpfacturaciondemo.misarticulos.CorteArticulos.Fila;
import com.nexbytes.wpfacturaciondemo.misarticulos.CorteArticulos.Movimiento;
import com.nexbytes.wpfacturaciondemo.misarticulos.CorteArticulos.Stock;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class CorteArticulosTest {

    private static final String YO = "uid-yo";
    private static final String OTRO = "uid-otro";

    @Test public void diaCompletoCuadra() {
        Corte c = CorteArticulos.calcular(Arrays.asList(
                mov("ENVIO", "aud", 5, 10, 15, YO),
                mov("VENTA", "aud", 3, 15, 12, YO),
                mov("ANULACION", "aud", 1, 12, 13, YO),
                mov("RETIRO", "aud", 13, 13, 0, YO)),
                stock(), YO);

        Fila f = c.getFilas().get(0);
        assertEquals(10, f.getInicio());
        assertEquals(5, f.getRecibido());
        assertEquals(3, f.getVendido());
        assertEquals(1, f.getDevuelto());
        assertEquals(13, f.getRetirado());
        assertEquals(Long.valueOf(0), f.getQueda());
        assertTrue(f.cuadra());
    }

    @Test public void hoyLoQueQuedaEsElStockRealYSiNoCoincideNoCuadra() {
        // Los movimientos dicen 12, pero el carrito tiene 11 (algo cambió el stock sin movimiento)
        Corte c = CorteArticulos.calcular(Collections.singletonList(
                mov("VENTA", "aud", 3, 15, 12, YO)),
                stock("aud", "Audífonos", 11), YO);

        Fila f = c.getFilas().get(0);
        assertEquals(12, f.getEsperado());
        assertEquals(Long.valueOf(11), f.getQueda());
        assertFalse(f.cuadra());
        assertEquals(1, c.getFilasQueNoCuadran());
    }

    @Test public void hoyIncluyeProductosSinMovimientosConInicioIgualAlStock() {
        Corte c = CorteArticulos.calcular(Collections.emptyList(), stock("cab", "Cable", 7), YO);

        Fila f = c.getFilas().get(0);
        assertEquals(7, f.getInicio());
        assertEquals(Long.valueOf(7), f.getQueda());
        assertTrue(f.cuadra());
        assertFalse(c.isSinMovimientos());
    }

    @Test public void unDiaPasadoUsaElDespuesDelUltimoMovimiento() {
        Corte c = CorteArticulos.calcular(Arrays.asList(
                mov("VENTA", "aud", 2, 10, 8, YO),
                mov("VENTA", "aud", 1, 8, 7, YO)),
                null, YO);

        Fila f = c.getFilas().get(0);
        assertEquals(10, f.getInicio());
        assertEquals(Long.valueOf(7), f.getQueda());
        assertTrue(f.cuadra());
    }

    @Test public void separaLoVendidoPorTiYPorOtros() {
        Corte c = CorteArticulos.calcular(Arrays.asList(
                mov("VENTA", "aud", 2, 10, 8, YO),
                mov("VENTA", "aud", 3, 8, 5, OTRO)),
                stock("aud", "A", 5), YO);

        Fila f = c.getFilas().get(0);
        assertEquals(2, f.getVendidoPorTi());
        assertEquals(3, f.getVendidoPorOtros());
        assertEquals(5, f.getVendido());
        assertTrue(c.hayVentasDeOtros());
        assertTrue(f.cuadra());
    }

    @Test public void anulacionHaciaLaBodegaNoCuentaEnElCarrito() {
        Corte c = CorteArticulos.calcular(Collections.singletonList(
                new Movimiento("ANULACION", "aud", "A", 4, 100, 104, YO, true, null, null)),
                null, YO);

        assertTrue(c.getFilas().isEmpty());
    }

    @Test public void fusionSumaAlQueSeQuedaYRetiraDelDuplicado() {
        Corte c = CorteArticulos.calcular(Collections.singletonList(
                new Movimiento("FUSION", "keep", "Bueno", 4, 2, 6, YO, false, "dup", "Duplicado")),
                stock("keep", "Bueno", 6), YO);

        Fila keep = buscar(c, "keep");
        assertEquals(2, keep.getInicio());
        assertEquals(4, keep.getRecibido());
        assertTrue(keep.cuadra());

        Fila dup = buscar(c, "dup");
        assertEquals(4, dup.getInicio());
        assertEquals(4, dup.getRetirado());
        assertEquals(Long.valueOf(0), dup.getQueda());
        assertTrue(dup.cuadra());
    }

    @Test public void duplicadoConVentasAntesDeLaFusionTambienCuadra() {
        Corte c = CorteArticulos.calcular(Arrays.asList(
                mov("VENTA", "dup", 1, 5, 4, YO),
                new Movimiento("FUSION", "keep", "Bueno", 4, 0, 4, YO, false, "dup", "Duplicado")),
                stock("keep", "Bueno", 4), YO);

        Fila dup = buscar(c, "dup");
        assertEquals(5, dup.getInicio());
        assertEquals(1, dup.getVendido());
        assertEquals(4, dup.getRetirado());
        assertTrue(dup.cuadra());
    }

    @Test public void diaSinMovimientosMuestraVendidoYQuedaSinCuadre() {
        List<ResumenArticulos.Producto> vendidos = Collections.singletonList(
                new ResumenArticulos.Producto("aud", "Audífonos", 3, 30, 9));

        Corte hoy = CorteArticulos.sinMovimientos(vendidos, stock("aud", "Audífonos", 5));
        assertTrue(hoy.isSinMovimientos());
        assertEquals(3, hoy.getFilas().get(0).getVendido());
        assertEquals(Long.valueOf(5), hoy.getFilas().get(0).getQueda());

        Corte pasado = CorteArticulos.sinMovimientos(vendidos, null);
        assertNull(pasado.getFilas().get(0).getQueda());
        assertTrue(pasado.getFilas().get(0).cuadra());
    }

    @Test public void totalesDelCorte() {
        Corte c = CorteArticulos.calcular(Arrays.asList(
                mov("VENTA", "a", 2, 10, 8, YO),
                mov("VENTA", "b", 1, 3, 2, YO)),
                stock("a", "A", 8, "b", "B", 2), YO);

        assertEquals(3, c.getVendido());
        assertEquals(10, c.getQueda());
        assertEquals(0, c.getFilasQueNoCuadran());
    }

    // --- ayudas ---

    private static Movimiento mov(String tipo, String sku, long cantidad, long antes, long despues, String uid) {
        return new Movimiento(tipo, sku, sku, cantidad, antes, despues, uid, false, null, null);
    }

    private static Map<String, Stock> stock(Object... datos) {
        Map<String, Stock> m = new HashMap<>();
        for (int i = 0; i < datos.length; i += 3) {
            m.put((String) datos[i], new Stock((String) datos[i + 1], ((Number) datos[i + 2]).longValue()));
        }
        return m;
    }

    private static Fila buscar(Corte c, String sku) {
        for (Fila f : c.getFilas()) if (f.getSku().equals(sku)) return f;
        throw new AssertionError("No está " + sku);
    }
}
