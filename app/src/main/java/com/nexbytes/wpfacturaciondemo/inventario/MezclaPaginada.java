package com.nexbytes.wpfacturaciondemo.inventario;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Une varias fuentes ordenadas (cada una ya en el orden de {@code orden}) y las entrega de a páginas
 * sin pedir de más: a cada fuente le pide una página solo cuando se le acabó lo que había traído y
 * hace falta su siguiente elemento para saber cuál va primero.
 *
 * No es seguro entre hilos: llamar {@link #siguiente} de nuevo solo después de su respuesta.
 */
public final class MezclaPaginada<T> {

    /** Entrega hasta {@code cantidad} elementos después de los anteriores; menos (o ninguno) si se acabó. */
    public interface Fuente<T> {
        void pedir(int cantidad, Consumer<List<T>> alRecibir, Consumer<Exception> alFallar);
    }

    public interface Respuesta<T> {
        void onPagina(List<T> elementos, boolean hayMas);
        void onError(Exception e);
    }

    private static final class Estado<T> {
        final Fuente<T> fuente;
        final Deque<T> pendientes = new ArrayDeque<>();
        boolean agotada;

        Estado(Fuente<T> fuente) { this.fuente = fuente; }
    }

    private final List<Estado<T>> fuentes = new ArrayList<>();
    private final Comparator<T> orden;
    private final Predicate<T> filtro;
    private final int tamanoPedido;

    /**
     * @param filtro       los que no pasan se descartan (filtros que el servidor no pudo aplicar)
     * @param tamanoPedido elementos que se piden a una fuente cada vez
     */
    public MezclaPaginada(List<Fuente<T>> fuentes, Comparator<T> orden, Predicate<T> filtro, int tamanoPedido) {
        for (Fuente<T> f : fuentes) this.fuentes.add(new Estado<>(f));
        this.orden = orden;
        this.filtro = filtro;
        this.tamanoPedido = tamanoPedido;
    }

    public boolean hayMas() {
        for (Estado<T> e : fuentes) if (!e.agotada || !e.pendientes.isEmpty()) return true;
        return false;
    }

    /**
     * Hasta {@code cantidad} elementos que pasan el filtro. Con filtros que descarta, puede devolver
     * menos aunque haya más: se detiene tras {@code maxPedidos} pedidos para no leer sin límite.
     */
    public void siguiente(int cantidad, int maxPedidos, Respuesta<T> respuesta) {
        continuar(new ArrayList<>(), cantidad, maxPedidos, respuesta);
    }

    private void continuar(List<T> salida, int cantidad, int pedidosRestantes, Respuesta<T> respuesta) {
        while (salida.size() < cantidad) {
            Estado<T> sinDatos = null;
            Estado<T> primero = null;
            for (Estado<T> e : fuentes) {
                if (e.pendientes.isEmpty()) {
                    if (!e.agotada) {
                        sinDatos = e;
                        break;
                    }
                    continue;
                }
                if (primero == null || orden.compare(e.pendientes.peekFirst(), primero.pendientes.peekFirst()) < 0) {
                    primero = e;
                }
            }
            if (sinDatos != null) {
                if (pedidosRestantes <= 0) break;
                Estado<T> pedir = sinDatos;
                int restantes = pedidosRestantes - 1;
                pedir.fuente.pedir(tamanoPedido, recibidos -> {
                    pedir.pendientes.addAll(recibidos);
                    if (recibidos.size() < tamanoPedido) pedir.agotada = true;
                    continuar(salida, cantidad, restantes, respuesta);
                }, respuesta::onError);
                return;
            }
            if (primero == null) break;
            T elemento = primero.pendientes.pollFirst();
            if (filtro.test(elemento)) salida.add(elemento);
        }
        respuesta.onPagina(salida, hayMas());
    }
}
