package com.nexbytes.wpfacturaciondemo.inventario;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

public class MezclaPaginadaTest {

    /** Fuente en memoria, ya ordenada de mayor a menor; cuenta lo que entrega. */
    private static final class Lista implements MezclaPaginada.Fuente<Integer> {
        final List<Integer> datos;
        int posicion;
        final AtomicInteger entregados = new AtomicInteger();

        Lista(Integer... datos) { this.datos = Arrays.asList(datos); }

        @Override
        public void pedir(int cantidad, java.util.function.Consumer<List<Integer>> alRecibir,
                          java.util.function.Consumer<Exception> alFallar) {
            List<Integer> pagina = new ArrayList<>(datos.subList(posicion, Math.min(datos.size(), posicion + cantidad)));
            posicion += pagina.size();
            entregados.addAndGet(pagina.size());
            alRecibir.accept(pagina);
        }
    }

    private static final Comparator<Integer> DESC = Comparator.reverseOrder();

    private static List<Integer> pagina(MezclaPaginada<Integer> m, int cantidad, AtomicReference<Boolean> hayMas) {
        AtomicReference<List<Integer>> salida = new AtomicReference<>();
        m.siguiente(cantidad, 20, new MezclaPaginada.Respuesta<Integer>() {
            @Override public void onPagina(List<Integer> elementos, boolean mas) {
                salida.set(elementos);
                hayMas.set(mas);
            }
            @Override public void onError(Exception e) { throw new AssertionError(e); }
        });
        return salida.get();
    }

    @Test
    public void mezclaEnOrdenYPagina() {
        Lista a = new Lista(10, 7, 4, 1);
        Lista b = new Lista(9, 8, 3);
        MezclaPaginada<Integer> m = new MezclaPaginada<>(Arrays.asList(a, b), DESC, x -> true, 2);
        AtomicReference<Boolean> hayMas = new AtomicReference<>();
        assertEquals(Arrays.asList(10, 9, 8), pagina(m, 3, hayMas));
        assertTrue(hayMas.get());
        assertEquals(Arrays.asList(7, 4, 3), pagina(m, 3, hayMas));
        assertEquals(Collections.singletonList(1), pagina(m, 3, hayMas));
        assertFalse(hayMas.get());
    }

    @Test
    public void noPideMasDeLoNecesario() {
        Lista a = new Lista(10, 9, 8, 7, 6, 5);
        Lista b = new Lista(1);
        MezclaPaginada<Integer> m = new MezclaPaginada<>(Arrays.asList(a, b), DESC, x -> true, 2);
        assertEquals(Arrays.asList(10, 9), pagina(m, 2, new AtomicReference<>()));
        // Para saber que 10 y 9 van primero bastó una página de cada fuente
        assertEquals(2, a.entregados.get());
        assertEquals(1, b.entregados.get());
    }

    @Test
    public void filtroDescartaYSigueBuscando() {
        Lista a = new Lista(10, 9, 8, 7, 6, 5, 4);
        MezclaPaginada<Integer> m = new MezclaPaginada<>(Collections.singletonList(a), DESC, x -> x % 2 == 0, 2);
        AtomicReference<Boolean> hayMas = new AtomicReference<>();
        assertEquals(Arrays.asList(10, 8, 6), pagina(m, 3, hayMas));
        assertEquals(Collections.singletonList(4), pagina(m, 3, hayMas));
        assertFalse(hayMas.get());
    }

    @Test
    public void conLimiteDePedidosDevuelveLoQueHayaYDiceQueHayMas() {
        Lista a = new Lista(9, 7, 5, 3, 1, 0);
        MezclaPaginada<Integer> m = new MezclaPaginada<>(Collections.singletonList(a), DESC, x -> x == 0, 2);
        AtomicReference<List<Integer>> salida = new AtomicReference<>();
        AtomicReference<Boolean> hayMas = new AtomicReference<>();
        m.siguiente(5, 1, new MezclaPaginada.Respuesta<Integer>() {
            @Override public void onPagina(List<Integer> elementos, boolean mas) { salida.set(elementos); hayMas.set(mas); }
            @Override public void onError(Exception e) { throw new AssertionError(e); }
        });
        assertTrue(salida.get().isEmpty());
        assertTrue(hayMas.get());
        assertEquals(Collections.singletonList(0), pagina(m, 5, hayMas));
    }

    @Test
    public void sinFuentesNoHayMas() {
        MezclaPaginada<Integer> m = new MezclaPaginada<>(Collections.emptyList(), DESC, x -> true, 2);
        AtomicReference<Boolean> hayMas = new AtomicReference<>();
        assertTrue(pagina(m, 3, hayMas).isEmpty());
        assertFalse(hayMas.get());
    }
}
