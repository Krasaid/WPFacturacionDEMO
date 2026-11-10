package com.nexbytes.wpfacturaciondemo.inventario;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Comprueba que todo el stock tenga registro: en cada producto, cada "antes" es el "después" del
 * movimiento anterior y el último "después" es el stock actual. Un salto es un cambio de stock que no
 * pasó por la app (o por una versión que no lo registraba).
 *
 * Donde la cadena empieza con unidades (productos de antes de la bitácora) no es un error: se informa
 * como inicio del registro.
 */
public final class VerificadorBitacora {

    private VerificadorBitacora() {}

    public static final class Hallazgo {
        public enum Tipo { SIN_REGISTRO, INICIO_DEL_REGISTRO }

        public final Tipo tipo;
        /** Null: la bodega. */
        @Nullable public final String carritoId;
        public final String productoId;
        /** Lo que dice la bitácora. En un inicio del registro, 0. */
        public final long esperado;
        /** Lo que había de verdad: el "antes" siguiente o el stock actual. */
        public final long actual;
        /** Último movimiento antes del salto; null si el salto es antes del primero. */
        @Nullable public final RegistroBitacora previo;
        /** Movimiento que muestra el salto; null si el salto se ve contra el stock actual. */
        @Nullable public final RegistroBitacora siguiente;

        Hallazgo(Tipo tipo, @Nullable String carritoId, String productoId, long esperado, long actual,
                 @Nullable RegistroBitacora previo, @Nullable RegistroBitacora siguiente) {
            this.tipo = tipo;
            this.carritoId = carritoId;
            this.productoId = productoId;
            this.esperado = esperado;
            this.actual = actual;
            this.previo = previo;
            this.siguiente = siguiente;
        }

        public boolean esError() { return tipo == Tipo.SIN_REGISTRO; }

        @Override public String toString() {
            return tipo + " " + (carritoId != null ? carritoId : "bodega") + "/" + productoId
                    + " esperado=" + esperado + " actual=" + actual
                    + " entre " + (previo != null ? previo.getId() : "inicio")
                    + " y " + (siguiente != null ? siguiente.getId() : "ahora");
        }
    }

    /** Orden de la bitácora: por fecha y, a igual fecha, por id. Sin fecha va al final. */
    static final Comparator<RegistroBitacora> CRONOLOGICO = Comparator
            .comparing((RegistroBitacora r) -> r.getFecha() != null ? r.getFecha() : new Date(Long.MAX_VALUE))
            .thenComparing(RegistroBitacora::getId);

    private static final class Estado {
        long valor;
        @Nullable RegistroBitacora ultimo;
    }

    /** Bitácora de la bodega de un producto contra su stock_almacen. */
    public static List<Hallazgo> revisarBodega(String productoId, List<RegistroBitacora> movimientos, long stockActual) {
        List<RegistroBitacora> orden = new ArrayList<>(movimientos);
        orden.sort(CRONOLOGICO);
        List<Hallazgo> hallazgos = new ArrayList<>();
        Map<String, Estado> estados = new LinkedHashMap<>();
        for (RegistroBitacora m : orden) avanzar(null, estados, productoId, m, hallazgos);
        cerrar(null, estados, productoId, stockActual, hallazgos);
        return hallazgos;
    }

    /**
     * Bitácora de un carrito contra sus documentos de stock (sin documento = 0). Las anulaciones
     * devueltas a la bodega no tocan el carrito. Una fusión deja en 0 al duplicado sin escribirle
     * movimiento: lo que movió debe ser lo que el duplicado tenía.
     */
    public static List<Hallazgo> revisarCarrito(String carritoId, List<RegistroBitacora> movimientos,
                                                Map<String, Long> stockActual) {
        List<RegistroBitacora> orden = new ArrayList<>(movimientos);
        orden.sort(CRONOLOGICO);
        List<Hallazgo> hallazgos = new ArrayList<>();
        Map<String, Estado> estados = new LinkedHashMap<>();
        for (RegistroBitacora m : orden) {
            if (m.isAlAlmacen()) continue;
            if (MovimientoStock.FUSION.equals(m.getTipo()) && m.getOrigenId() != null) {
                Estado duplicado = estados.get(m.getOrigenId());
                if (duplicado == null) {
                    if (m.getCantidad() != 0) {
                        hallazgos.add(new Hallazgo(Hallazgo.Tipo.INICIO_DEL_REGISTRO, carritoId, m.getOrigenId(),
                                0, m.getCantidad(), null, m));
                    }
                    duplicado = new Estado();
                    estados.put(m.getOrigenId(), duplicado);
                } else if (duplicado.valor != m.getCantidad()) {
                    hallazgos.add(new Hallazgo(Hallazgo.Tipo.SIN_REGISTRO, carritoId, m.getOrigenId(),
                            duplicado.valor, m.getCantidad(), duplicado.ultimo, m));
                }
                duplicado.valor = 0;
                duplicado.ultimo = m;
            }
            avanzar(carritoId, estados, m.getProductoId(), m, hallazgos);
        }
        Set<String> productos = new LinkedHashSet<>(estados.keySet());
        productos.addAll(stockActual.keySet());
        for (String sku : productos) {
            Long actual = stockActual.get(sku);
            cerrar(carritoId, estados, sku, actual != null ? actual : 0, hallazgos);
        }
        return hallazgos;
    }

    private static void avanzar(@Nullable String carritoId, Map<String, Estado> estados, String productoId,
                                RegistroBitacora m, List<Hallazgo> hallazgos) {
        Estado e = estados.get(productoId);
        if (e == null) {
            e = new Estado();
            estados.put(productoId, e);
            if (m.getAntes() != 0) {
                hallazgos.add(new Hallazgo(Hallazgo.Tipo.INICIO_DEL_REGISTRO, carritoId, productoId,
                        0, m.getAntes(), null, m));
            }
        } else if (m.getAntes() != e.valor) {
            hallazgos.add(new Hallazgo(Hallazgo.Tipo.SIN_REGISTRO, carritoId, productoId,
                    e.valor, m.getAntes(), e.ultimo, m));
        }
        e.valor = m.getDespues();
        e.ultimo = m;
    }

    private static void cerrar(@Nullable String carritoId, Map<String, Estado> estados, String productoId,
                               long actual, List<Hallazgo> hallazgos) {
        Estado e = estados.get(productoId);
        if (e == null) {
            // Unidades sin ningún movimiento: el stock es de antes de la bitácora
            if (actual != 0) {
                hallazgos.add(new Hallazgo(Hallazgo.Tipo.INICIO_DEL_REGISTRO, carritoId, productoId,
                        0, actual, null, null));
            }
        } else if (e.valor != actual) {
            hallazgos.add(new Hallazgo(Hallazgo.Tipo.SIN_REGISTRO, carritoId, productoId,
                    e.valor, actual, e.ultimo, null));
        }
    }
}
