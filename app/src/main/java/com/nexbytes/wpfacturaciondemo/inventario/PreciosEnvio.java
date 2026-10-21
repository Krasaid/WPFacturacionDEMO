package com.nexbytes.wpfacturaciondemo.inventario;

import androidx.annotation.Nullable;

/**
 * Qué precios congelados quedan en el carrito al enviarle stock. El precio del carrito nunca
 * cambia sin que el admin lo decida: si ya tiene unidades del producto a otro precio base, hay
 * que preguntar. Sin unidades (cantidad 0) no hay nada vendiéndose al precio anterior y se
 * actualiza sin preguntar.
 */
public final class PreciosEnvio {

    private PreciosEnvio() {}

    /** Respuesta del admin a "¿Actualizar el precio del carrito?". */
    public static final class Decision {
        private final boolean actualizar;
        private final double precioAceptado;

        private Decision(boolean actualizar, double precioAceptado) {
            this.actualizar = actualizar;
            this.precioAceptado = precioAceptado;
        }

        public static Decision mantener() { return new Decision(false, 0); }

        /** Aplica exactamente el precio que se le mostró; si el inventario ya tiene otro, se vuelve a preguntar. */
        public static Decision actualizarA(double precioMostrado) { return new Decision(true, precioMostrado); }
    }

    public static final class Resultado {
        private final boolean requiereDecision;
        private final double precioBase;
        private final double precioCompra;
        private final boolean precioCambiado;

        Resultado(boolean requiereDecision, double precioBase, double precioCompra, boolean precioCambiado) {
            this.requiereDecision = requiereDecision;
            this.precioBase = precioBase;
            this.precioCompra = precioCompra;
            this.precioCambiado = precioCambiado;
        }

        /** Hay que preguntar (o volver a preguntar) al admin con los precios actuales: no se envía nada. */
        public boolean requiereDecision() { return requiereDecision; }
        public double getPrecioBase() { return precioBase; }
        public double getPrecioCompra() { return precioCompra; }
        /** El precio base congelado del carrito cambia (pasa a ser el del inventario). */
        public boolean isPrecioCambiado() { return precioCambiado; }
    }

    /**
     * @param existeEnCarrito el carrito ya tiene un doc de stock de este producto
     * @param cantidadCarrito cantidad_disponible actual del carrito (0 si no existe)
     * @param decision respuesta del admin si ya se le preguntó; null = aún no
     */
    public static Resultado resolver(boolean existeEnCarrito, long cantidadCarrito,
                                     double baseCarrito, double compraCarrito,
                                     double baseMaestro, double compraMaestro,
                                     @Nullable Decision decision) {
        if (!existeEnCarrito) {
            return new Resultado(false, baseMaestro, compraMaestro, false);
        }

        boolean distinto = !mismoPrecio(baseCarrito, baseMaestro);

        if (cantidadCarrito <= 0) {
            // Nada se vende al precio anterior: se toman los del inventario sin preguntar
            double compra = compraMaestro > 0 ? compraMaestro : compraCarrito;
            return new Resultado(false, baseMaestro, compra, distinto);
        }

        if (distinto) {
            if (decision == null) {
                return new Resultado(true, baseCarrito, compraCarrito, false);
            }
            if (decision.actualizar) {
                if (!mismoPrecio(decision.precioAceptado, baseMaestro)) {
                    // El inventario cambió desde que se preguntó: volver a preguntar
                    return new Resultado(true, baseCarrito, compraCarrito, false);
                }
                return new Resultado(false, baseMaestro, compraMaestro, true);
            }
        }

        // Se conserva el precio del carrito; el costo solo se rellena si falta (como actualizarProducto)
        double compra = compraCarrito > 0 ? compraCarrito : compraMaestro;
        return new Resultado(false, baseCarrito, compra, false);
    }

    /** descuento_max se copia siempre del inventario; esto dice si el envío lo cambia (para el historial). */
    public static boolean cambiaDescuento(boolean existeEnCarrito, long descuentoCarrito, long descuentoMaestro) {
        return existeEnCarrito && descuentoCarrito != descuentoMaestro;
    }

    /** Iguales al centavo: los precios se guardan redondeados a 2 decimales. */
    public static boolean mismoPrecio(double a, double b) {
        return Math.round(a * 100.0) == Math.round(b * 100.0);
    }
}
