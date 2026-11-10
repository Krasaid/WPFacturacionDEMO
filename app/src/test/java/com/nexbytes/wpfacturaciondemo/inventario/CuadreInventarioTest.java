package com.nexbytes.wpfacturaciondemo.inventario;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.nexbytes.wpfacturaciondemo.inventario.CuadreInventario.Clase;
import com.nexbytes.wpfacturaciondemo.inventario.CuadreInventario.Evento;
import com.nexbytes.wpfacturaciondemo.inventario.CuadreInventario.Fila;
import com.nexbytes.wpfacturaciondemo.inventario.CuadreInventario.FuenteInicial;
import com.nexbytes.wpfacturaciondemo.inventario.CuadreInventario.Observacion;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class CuadreInventarioTest {

    /** Minuto m del día de prueba; el rango empieza en el minuto 100. */
    private static Date t(long minuto) { return new Date(minuto * 60_000L); }

    private static final Date DESDE = t(100);

    private static Evento venta(String sku, long q, long min, String ventaId) {
        return new Evento(sku, t(min), -q, Clase.VENTA, ventaId, "Vend", null, false);
    }

    private static Evento anulacion(String sku, long q, long min, String ventaId) {
        return new Evento(sku, t(min), q, Clase.ANULACION, ventaId, "Vend", "ANULACION", false);
    }

    private static Evento envio(String sku, long q, long min) {
        return new Evento(sku, t(min), q, Clase.RECIBIDO, null, "Admin", "ENVIO", false);
    }

    private static Evento retiro(String sku, long q, long min) {
        return new Evento(sku, t(min), -q, Clase.RETIRADO, null, "Admin", "RETIRO", false);
    }

    private static Observacion obs(String sku, long min, long antes, long despues) {
        return new Observacion(sku, t(min), antes, despues, false);
    }

    private static Map<String, Long> stock(Object... pares) {
        Map<String, Long> m = new HashMap<>();
        for (int i = 0; i < pares.length; i += 2) m.put((String) pares[i], ((Number) pares[i + 1]).longValue());
        return m;
    }

    private static Fila unica(List<Fila> filas) {
        assertEquals(String.valueOf(filas), 1, filas.size());
        return filas.get(0);
    }

    private static List<Fila> calcular(Date hasta, List<Evento> ev, List<Observacion> ob, Map<String, Long> st) {
        return CuadreInventario.calcular(DESDE, hasta, new ArrayList<>(ev), ob, st, id -> null);
    }

    @Test
    public void cuadraConEnvioYVentasSinMovimientoDeVenta() {
        // Envío con movimiento en el rango; las ventas salen de items (versión vieja: sin movimiento)
        Fila f = unica(calcular(null,
                Arrays.asList(envio("A", 5, 110), venta("A", 2, 120, "v1"), venta("A", 1, 130, "v2")),
                Collections.singletonList(obs("A", 110, 3, 8)), stock("A", 5)));
        assertEquals(3, f.inicial);
        assertEquals(FuenteInicial.MOVIMIENTO_DEL_RANGO, f.fuenteInicial);
        assertEquals(5, f.recibido);
        assertEquals(3, f.vendido);
        assertEquals(5, f.deberia);
        assertEquals(0, f.diferencia());
        assertFalse(f.tieneDiferencia());
        assertEquals(3, f.operaciones.size());
    }

    @Test
    public void ventasAntesDelPrimerMovimientoAjustanElInicial() {
        // Venta a las 105 (sin movimiento), envío a las 110 con antes=8: al inicio había 10
        Fila f = unica(calcular(null,
                Arrays.asList(venta("A", 2, 105, "v1"), envio("A", 4, 110)),
                Collections.singletonList(obs("A", 110, 8, 12)), stock("A", 12)));
        assertEquals(10, f.inicial);
        assertEquals(0, f.diferencia());
    }

    @Test
    public void bajaSinVentaNiMovimientoEsDiferencia() {
        Fila f = unica(calcular(null,
                Arrays.asList(envio("A", 10, 110), venta("A", 1, 120, "v1")),
                Collections.singletonList(obs("A", 110, 0, 10)), stock("A", 1)));
        assertEquals(9, f.deberia);
        assertEquals(1, f.hay);
        assertEquals(-8, f.diferencia());
        assertTrue(f.tieneDiferencia());
    }

    @Test
    public void sinMovimientoEnElRangoUsaElUltimoAnterior() {
        // Envío a las 50 (antes del rango) deja 10; luego solo ventas
        Fila f = unica(calcular(null,
                Arrays.asList(envio("A", 10, 50), venta("A", 2, 80, "v0"), venta("A", 1, 120, "v1")),
                Collections.singletonList(obs("A", 50, 0, 10)), stock("A", 3)));
        assertEquals(FuenteInicial.MOVIMIENTO_ANTERIOR, f.fuenteInicial);
        assertEquals(8, f.inicial);
        assertEquals(1, f.vendido);
        assertEquals(7, f.deberia);
        assertEquals(-4, f.diferencia());
    }

    @Test
    public void sinNingunMovimientoNoHayReferencia() {
        Fila f = unica(calcular(null, Collections.singletonList(venta("A", 2, 120, "v1")),
                Collections.emptyList(), stock("A", 5)));
        assertEquals(FuenteInicial.CALCULADO, f.fuenteInicial);
        assertEquals(7, f.inicial);
        assertEquals(0, f.diferencia());
        assertFalse(f.tieneReferencia());
        assertFalse(f.tieneDiferencia());
    }

    @Test
    public void ventaAnuladaEnElRangoNoCuentaComoVendidaNiAnulada() {
        Fila f = unica(calcular(null,
                Arrays.asList(envio("A", 5, 110), venta("A", 3, 120, "v1"), anulacion("A", 3, 125, "v1")),
                Collections.singletonList(obs("A", 110, 0, 5)), stock("A", 5)));
        assertEquals(0, f.vendido);
        assertEquals(0, f.anulado);
        assertEquals(5, f.deberia);
        assertEquals(0, f.diferencia());
        assertEquals(3, f.operaciones.size());
    }

    @Test
    public void anulacionDeUnaVentaAnteriorAlRangoCuentaComoAnulada() {
        Fila f = unica(calcular(null,
                Arrays.asList(envio("A", 5, 50), venta("A", 2, 90, "v0"), anulacion("A", 2, 110, "v0")),
                Arrays.asList(obs("A", 50, 0, 5), obs("A", 110, 3, 5)), stock("A", 5)));
        assertEquals(3, f.inicial);
        assertEquals(0, f.vendido);
        assertEquals(2, f.anulado);
        assertEquals(0, f.diferencia());
    }

    @Test
    public void retiroYHastaEnElPasado() {
        // Rango [100, 200): envío 6 a las 110, retiro a las 150; después del rango, otro envío de 4
        Fila f = unica(calcular(t(200),
                Arrays.asList(envio("A", 6, 110), retiro("A", 6, 150), envio("A", 4, 250)),
                Arrays.asList(obs("A", 110, 0, 6), obs("A", 150, 6, 0), obs("A", 250, 0, 4)), stock("A", 4)));
        assertEquals(6, f.recibido);
        assertEquals(6, f.retirado);
        assertEquals(0, f.hay);
        assertFalse(f.hayEsActual);
        assertEquals(0, f.diferencia());
    }

    @Test
    public void fusionadoSeSumaAlQueSeQueda() {
        // D se fusionó en A a las 130: D tenía 3 (vendió 1 antes); el pase es interno a la fila de A
        List<Evento> ev = new ArrayList<>(Arrays.asList(
                envio("A", 5, 110), envio("D", 4, 112), venta("D", 1, 120, "v1"),
                new Evento("D", t(130), -3, Clase.FUSION, null, "Admin", "FUSION", false),
                new Evento("A", t(130), 3, Clase.FUSION, null, "Admin", "FUSION", false),
                venta("A", 2, 140, "v2")));
        List<Observacion> ob = Arrays.asList(obs("A", 110, 0, 5), obs("D", 112, 0, 4),
                new Observacion("A", t(130), 5, 8, true));
        Map<String, String> fusion = new HashMap<>();
        fusion.put("D", "A");
        List<Fila> filas = CuadreInventario.calcular(DESDE, null, ev, ob, stock("A", 6), fusion::get);
        Fila f = unica(filas);
        assertEquals("A", f.productoId);
        assertTrue(f.fusionados.contains("D"));
        assertEquals(9, f.recibido);
        assertEquals(3, f.vendido);
        assertEquals(0, f.inicial);
        assertEquals(6, f.deberia);
        assertEquals(0, f.diferencia());
    }

    @Test
    public void lasDiferenciasVanPrimero() {
        List<Fila> filas = calcular(null,
                Arrays.asList(envio("A", 5, 110), envio("B", 5, 110), venta("C", 1, 120, "v1")),
                Arrays.asList(obs("A", 110, 0, 5), obs("B", 110, 0, 5)), stock("A", 5, "B", 2, "C", 4));
        assertEquals("B", filas.get(0).productoId);
        assertEquals("A", filas.get(1).productoId);
        assertEquals("C", filas.get(2).productoId);
    }

    @Test
    public void productoSinNadaNoAparece() {
        assertTrue(calcular(null, Collections.emptyList(), Collections.emptyList(), stock("Z", 0)).isEmpty());
    }

    @Test
    public void ventasSinMovimientoSoloLasDelRangoSinRegistro() {
        Map<String, Date> ventas = new HashMap<>();
        ventas.put("vieja1", t(110));     // en el rango, sin movimiento: versión antigua
        ventas.put("vieja2", t(150));     // ídem
        ventas.put("nueva", t(120));      // en el rango, con su movimiento VENTA
        ventas.put("antes", t(90));       // antes del rango: no cuenta
        ventas.put("despues", t(300));    // después del hasta: no cuenta
        java.util.Set<String> conMovimiento = new java.util.HashSet<>(Arrays.asList("nueva", "otra"));
        assertEquals(2, CuadreInventario.ventasSinMovimiento(ventas, conMovimiento, DESDE, t(200)));
        assertEquals(3, CuadreInventario.ventasSinMovimiento(ventas, conMovimiento, DESDE, null));
    }

    @Test
    public void ventasSinMovimientoCeroSiTodasTienenRegistro() {
        Map<String, Date> ventas = new HashMap<>();
        ventas.put("a", t(110));
        assertEquals(0, CuadreInventario.ventasSinMovimiento(ventas, Collections.singleton("a"), DESDE, null));
        assertEquals(0, CuadreInventario.ventasSinMovimiento(Collections.emptyMap(), Collections.emptySet(), DESDE, null));
    }
}
