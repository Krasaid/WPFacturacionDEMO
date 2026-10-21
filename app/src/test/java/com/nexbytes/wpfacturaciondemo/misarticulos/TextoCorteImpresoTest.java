package com.nexbytes.wpfacturaciondemo.misarticulos;

import com.nexbytes.wpfacturaciondemo.misarticulos.CorteArticulos.Corte;
import com.nexbytes.wpfacturaciondemo.misarticulos.CorteArticulos.Movimiento;
import com.nexbytes.wpfacturaciondemo.misarticulos.CorteArticulos.Stock;
import com.nexbytes.wpfacturaciondemo.misarticulos.TextoCorteImpreso.Documento;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class TextoCorteImpresoTest {

    private static final TextoCorteImpreso.Textos TEXTOS = new TextoCorteImpreso.Textos(
            "CORTE DE ARTICULOS", "Vendedor", "Carrito", "Producto", "Rec", "Dev", "Ven", "Qda",
            "Vendido", "Queda", "Por ti", "Por otros", "Desglose disponible desde la nueva version.",
            "%d productos no cuadran, avisa al administrador.", "! = no cuadra");

    @Test public void ningunaLineaPasaDe32Columnas() {
        Documento d = armar(corteConProblemas());

        for (String l : d.getTitulo()) assertTrue(l, l.length() <= 32);
        for (String l : d.getLineas()) assertTrue("'" + l + "'", l.length() <= 32);
    }

    @Test public void tablaCompletaConRecibidoYDevueltoSiLosNumerosCaben() {
        Documento d = armar(corteConProblemas());

        String encabezado = d.getLineas().get(3);
        assertTrue(encabezado, encabezado.contains("Rec") && encabezado.contains("Dev"));
        assertEquals(32, encabezado.length());
    }

    @Test public void nombreLargoSeCorta() {
        Documento d = armar(corteConProblemas());

        String fila = buscar(d, "Audifonos inala");
        assertEquals(32, fila.length());
        assertFalse(fila.contains("Siaowe"));
    }

    @Test public void filaQueNoCuadraEmpiezaConSignoYHayPie() {
        Documento d = armar(corteConProblemas());

        assertTrue(buscar(d, "Cable").startsWith("!"));
        assertTrue(buscar(d, "Audifonos").startsWith(" "));
        String todo = String.join("\n", d.getLineas());
        assertTrue(todo.contains("1 productos no cuadran,"));
        assertTrue(todo.contains("! = no cuadra"));
    }

    @Test public void sinProblemasNoHayPie() {
        Corte c = CorteArticulos.calcular(Collections.singletonList(mov("VENTA", "a", "Cable", 1, 5, 4)),
                stock("a", "Cable", 4), "yo");

        String todo = String.join("\n", armar(c).getLineas());
        assertFalse(todo.contains("no cuadran"));
        assertFalse(todo.contains("!"));
    }

    @Test public void numerosGrandesUsanLaTablaCompacta() {
        Corte c = CorteArticulos.calcular(Collections.singletonList(mov("ENVIO", "a", "Cable", 1500, 0, 1500)),
                stock("a", "Cable", 1500), "yo");

        assertFalse(TextoCorteImpreso.usaTablaCompleta(c));
        Documento d = armar(c);
        assertFalse(d.getLineas().get(3).contains("Rec"));
        assertTrue(buscar(d, "Cable").contains("1500"));
        for (String l : d.getLineas()) assertTrue(l.length() <= 32);
    }

    @Test public void diaSinMovimientosUsaLaTablaCompactaYLaNota() {
        Corte c = CorteArticulos.sinMovimientos(Collections.singletonList(
                new ResumenArticulos.Producto("a", "Cable", 3, 30, 9)), null);

        Documento d = armar(c);
        assertTrue(buscar(d, "Cable").trim().endsWith("-"));
        assertTrue(String.join(" ", d.getLineas()).contains("Desglose disponible"));
    }

    @Test public void envolverPartePorPalabras() {
        List<String> l = TextoCorteImpreso.envolver("uno dos tres cuatro", 9);

        assertEquals(Arrays.asList("uno dos", "tres", "cuatro"), l);
    }

    // --- ayudas ---

    private static Documento armar(Corte c) {
        return TextoCorteImpreso.armar(c, "21/10/2026", "Ana Maria Lopez de la Cruz Hernandez", "carrito-centro", TEXTOS);
    }

    private static Corte corteConProblemas() {
        return CorteArticulos.calcular(Arrays.asList(
                mov("ENVIO", "aud", "Audifonos inalambricos Siaowe", 5, 10, 15),
                mov("VENTA", "aud", "Audifonos inalambricos Siaowe", 3, 15, 12),
                mov("VENTA", "cab", "Cable", 1, 5, 4)),
                stock("aud", "Audifonos inalambricos Siaowe", 12, "cab", "Cable", 3), "yo");
    }

    private static Movimiento mov(String tipo, String sku, String nombre, long cantidad, long antes, long despues) {
        return new Movimiento(tipo, sku, nombre, cantidad, antes, despues, "yo", false, null, null);
    }

    private static Map<String, Stock> stock(Object... datos) {
        Map<String, Stock> m = new HashMap<>();
        for (int i = 0; i < datos.length; i += 3) {
            m.put((String) datos[i], new Stock((String) datos[i + 1], ((Number) datos[i + 2]).longValue()));
        }
        return m;
    }

    private static String buscar(Documento d, String inicioNombre) {
        for (String l : d.getLineas()) if (l.length() > 1 && l.substring(1).startsWith(inicioNombre)) return l;
        throw new AssertionError("No está " + inicioNombre);
    }
}
