package com.nexbytes.wpfacturaciondemo.inventario;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import com.nexbytes.wpfacturaciondemo.inventario.VerificadorBitacora.Hallazgo;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class VerificadorBitacoraTest {

    private static final String C = "cart_001";

    private static RegistroBitacora mov(String id, String carrito, String sku, String tipo, long cantidad,
                                        long antes, long despues, long minuto) {
        return mov(id, carrito, sku, tipo, cantidad, antes, despues, minuto, false, null);
    }

    private static RegistroBitacora mov(String id, String carrito, String sku, String tipo, long cantidad,
                                        long antes, long despues, long minuto, boolean alAlmacen, String origen) {
        return new RegistroBitacora(id, carrito, sku, "Producto " + sku, tipo, cantidad, antes, despues,
                "uid", null, null, new Date(minuto * 60_000L), 2L, "2.0.0", alAlmacen, origen, null);
    }

    private static Map<String, Long> stock(Object... pares) {
        Map<String, Long> m = new HashMap<>();
        for (int i = 0; i < pares.length; i += 2) m.put((String) pares[i], ((Number) pares[i + 1]).longValue());
        return m;
    }

    @Test
    public void bodegaContinuaNoTieneHallazgos() {
        List<RegistroBitacora> movs = Arrays.asList(
                mov("creacion", null, "A", "CREACION", 10, 0, 10, 1),
                mov("e1", null, "A", "ENVIO", 4, 10, 6, 2),
                mov("a1", null, "A", "AGREGAR", 5, 6, 11, 3));
        assertTrue(VerificadorBitacora.revisarBodega("A", movs, 11).isEmpty());
    }

    @Test
    public void bodegaDesordenadaSeOrdenaPorFecha() {
        List<RegistroBitacora> movs = Arrays.asList(
                mov("a1", null, "A", "AGREGAR", 5, 6, 11, 3),
                mov("creacion", null, "A", "CREACION", 10, 0, 10, 1),
                mov("e1", null, "A", "ENVIO", 4, 10, 6, 2));
        assertTrue(VerificadorBitacora.revisarBodega("A", movs, 11).isEmpty());
    }

    @Test
    public void saltoEntreDosMovimientosDeBodega() {
        RegistroBitacora e1 = mov("e1", null, "A", "ENVIO", 4, 10, 6, 2);
        RegistroBitacora a1 = mov("a1", null, "A", "AGREGAR", 5, 9, 14, 3);
        List<Hallazgo> h = VerificadorBitacora.revisarBodega("A",
                Arrays.asList(mov("creacion", null, "A", "CREACION", 10, 0, 10, 1), e1, a1), 14);
        assertEquals(1, h.size());
        assertEquals(Hallazgo.Tipo.SIN_REGISTRO, h.get(0).tipo);
        assertNull(h.get(0).carritoId);
        assertEquals(6, h.get(0).esperado);
        assertEquals(9, h.get(0).actual);
        assertSame(e1, h.get(0).previo);
        assertSame(a1, h.get(0).siguiente);
    }

    @Test
    public void stockDeBodegaDistintoAlUltimoMovimiento() {
        RegistroBitacora e1 = mov("e1", null, "A", "ENVIO", 4, 10, 6, 2);
        List<Hallazgo> h = VerificadorBitacora.revisarBodega("A",
                Arrays.asList(mov("creacion", null, "A", "CREACION", 10, 0, 10, 1), e1), 1);
        assertEquals(1, h.size());
        assertEquals(6, h.get(0).esperado);
        assertEquals(1, h.get(0).actual);
        assertSame(e1, h.get(0).previo);
        assertNull(h.get(0).siguiente);
    }

    @Test
    public void productoAnteriorALaBitacoraEsInicioDelRegistro() {
        List<Hallazgo> h = VerificadorBitacora.revisarBodega("A",
                Collections.singletonList(mov("e1", null, "A", "ENVIO", 4, 30, 26, 2)), 26);
        assertEquals(1, h.size());
        assertEquals(Hallazgo.Tipo.INICIO_DEL_REGISTRO, h.get(0).tipo);
        assertEquals(30, h.get(0).actual);
        assertTrue(!h.get(0).esError());
    }

    @Test
    public void stockSinNingunMovimientoEsInicioDelRegistro() {
        List<Hallazgo> h = VerificadorBitacora.revisarBodega("A", Collections.emptyList(), 8);
        assertEquals(1, h.size());
        assertEquals(Hallazgo.Tipo.INICIO_DEL_REGISTRO, h.get(0).tipo);
        assertTrue(VerificadorBitacora.revisarBodega("B", Collections.emptyList(), 0).isEmpty());
    }

    @Test
    public void carritoContinuoConVentasYRetiro() {
        List<RegistroBitacora> movs = Arrays.asList(
                mov("e1", C, "A", "ENVIO", 5, 0, 5, 1),
                mov("v1", C, "A", "VENTA", 2, 5, 3, 2),
                mov("n1", C, "A", "ANULACION", 2, 3, 5, 3),
                mov("e2", C, "B", "ENVIO", 4, 0, 4, 4),
                mov("r1", C, "B", "RETIRO", 4, 4, 0, 5));
        assertTrue(VerificadorBitacora.revisarCarrito(C, movs, stock("A", 5)).isEmpty());
    }

    @Test
    public void cambioEnElCarritoSinMovimiento() {
        RegistroBitacora v1 = mov("v1", C, "A", "VENTA", 2, 5, 3, 2);
        List<Hallazgo> h = VerificadorBitacora.revisarCarrito(C,
                Arrays.asList(mov("e1", C, "A", "ENVIO", 5, 0, 5, 1), v1), stock("A", 9));
        assertEquals(1, h.size());
        assertEquals(C, h.get(0).carritoId);
        assertEquals(3, h.get(0).esperado);
        assertEquals(9, h.get(0).actual);
        assertSame(v1, h.get(0).previo);
    }

    @Test
    public void stockDeCarritoSinMovimientosEsInicioYDocumentoBorradoSinRetiroEsSalto() {
        List<Hallazgo> h = VerificadorBitacora.revisarCarrito(C,
                Collections.singletonList(mov("e1", C, "A", "ENVIO", 5, 0, 5, 1)), stock("Z", 7));
        assertEquals(2, h.size());
        Hallazgo a = h.get(0).productoId.equals("A") ? h.get(0) : h.get(1);
        Hallazgo z = h.get(0).productoId.equals("Z") ? h.get(0) : h.get(1);
        assertEquals(Hallazgo.Tipo.SIN_REGISTRO, a.tipo);
        assertEquals(5, a.esperado);
        assertEquals(0, a.actual);
        assertEquals(Hallazgo.Tipo.INICIO_DEL_REGISTRO, z.tipo);
        assertEquals(7, z.actual);
    }

    @Test
    public void anulacionAlAlmacenNoTocaElCarrito() {
        List<RegistroBitacora> movs = Arrays.asList(
                mov("e1", C, "A", "ENVIO", 5, 0, 5, 1),
                mov("v1", C, "A", "VENTA", 5, 5, 0, 2),
                mov("r1", C, "A", "RETIRO", 0, 0, 0, 3),
                mov("n1", C, "A", "ANULACION", 5, 20, 25, 4, true, null));
        assertTrue(VerificadorBitacora.revisarCarrito(C, movs, stock()).isEmpty());
    }

    @Test
    public void fusionDejaEnCeroAlDuplicado() {
        List<RegistroBitacora> movs = Arrays.asList(
                mov("e1", C, "A", "ENVIO", 5, 0, 5, 1),
                mov("e2", C, "D", "ENVIO", 3, 0, 3, 2),
                mov("f1", C, "A", "FUSION", 3, 5, 8, 3, false, "D"));
        assertTrue(VerificadorBitacora.revisarCarrito(C, movs, stock("A", 8)).isEmpty());
    }

    @Test
    public void fusionQueMueveDistintoDeLoQueTeniaElDuplicado() {
        RegistroBitacora f1 = mov("f1", C, "A", "FUSION", 4, 5, 9, 3, false, "D");
        List<Hallazgo> h = VerificadorBitacora.revisarCarrito(C, Arrays.asList(
                mov("e1", C, "A", "ENVIO", 5, 0, 5, 1),
                mov("e2", C, "D", "ENVIO", 3, 0, 3, 2), f1), stock("A", 9));
        assertEquals(1, h.size());
        assertEquals("D", h.get(0).productoId);
        assertEquals(3, h.get(0).esperado);
        assertEquals(4, h.get(0).actual);
        assertSame(f1, h.get(0).siguiente);
    }

    @Test
    public void carritoAnteriorALaBitacoraEsInicioYSigueLaCadena() {
        List<Hallazgo> h = VerificadorBitacora.revisarCarrito(C, Arrays.asList(
                mov("v1", C, "A", "VENTA", 1, 4, 3, 1),
                mov("v2", C, "A", "VENTA", 1, 3, 2, 2)), stock("A", 2));
        assertEquals(1, h.size());
        assertEquals(Hallazgo.Tipo.INICIO_DEL_REGISTRO, h.get(0).tipo);
        assertEquals(4, h.get(0).actual);
    }
}
