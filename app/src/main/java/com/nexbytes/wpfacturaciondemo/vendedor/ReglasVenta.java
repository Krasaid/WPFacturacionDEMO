package com.nexbytes.wpfacturaciondemo.vendedor;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.function.ToLongFunction;

/** Reglas de la venta que no dependen de Firestore ni de la UI (probadas en la JVM). */
public final class ReglasVenta {

    private ReglasVenta() {}

    public enum EstadoCobro {
        VACIO, PRECIOS_INVALIDOS, LISTO, PROCESANDO;

        public boolean habilitado() { return this == LISTO; }
    }

    /** Mientras la venta está en curso el botón queda bloqueado, aunque el ticket sea válido. */
    public static EstadoCobro estadoCobro(boolean ticketVacio, boolean preciosValidos, boolean procesando) {
        if (procesando) return EstadoCobro.PROCESANDO;
        if (ticketVacio) return EstadoCobro.VACIO;
        if (!preciosValidos) return EstadoCobro.PRECIOS_INVALIDOS;
        return EstadoCobro.LISTO;
    }

    /**
     * Suma las cantidades por producto_id, en el orden en que aparece cada producto.
     * Dos líneas del mismo producto deben descontar (o devolver) la suma, no solo la última.
     * Las líneas sin producto_id se ignoran.
     */
    public static <T> Map<String, Long> sumarPorProducto(Iterable<T> lineas,
                                                         Function<T, String> producto,
                                                         ToLongFunction<T> cantidad) {
        Map<String, Long> suma = new LinkedHashMap<>();
        for (T linea : lineas) {
            String id = producto.apply(linea);
            if (id == null) continue;
            Long previa = suma.get(id);
            suma.put(id, (previa != null ? previa : 0) + cantidad.applyAsLong(linea));
        }
        return suma;
    }

    /** Id fijo de cada item: un reintento de la transacción reescribe el mismo doc en vez de crear otro. */
    public static String idItem(int indice) {
        return String.format(Locale.US, "%03d", indice);
    }
}
