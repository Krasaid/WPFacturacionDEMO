package com.nexbytes.wpfacturaciondemo.inventario;

import androidx.annotation.Nullable;

/**
 * Qué precios congelados quedan en el carrito al enviarle stock. El precio del carrito nunca
 * cambia sin que el admin lo decida: si ya tiene el producto a otro precio base, hay que preguntar.
 */
public final class PreciosEnvio {

    private PreciosEnvio() {}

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

        /** El carrito tiene otro precio base y el admin todavía no eligió: no se puede enviar. */
        public boolean requiereDecision() { return requiereDecision; }
        public double getPrecioBase() { return precioBase; }
        public double getPrecioCompra() { return precioCompra; }
        /** El precio base congelado del carrito pasa a ser el del inventario. */
        public boolean isPrecioCambiado() { return precioCambiado; }
    }

    /**
     * @param existeEnCarrito el carrito ya tiene un doc de stock de este producto
     * @param actualizarPrecio decisión del admin cuando los precios base difieren; null = aún no preguntado
     */
    public static Resultado resolver(boolean existeEnCarrito, double baseCarrito, double compraCarrito,
                                     double baseMaestro, double compraMaestro, @Nullable Boolean actualizarPrecio) {
        if (!existeEnCarrito) {
            return new Resultado(false, baseMaestro, compraMaestro, false);
        }

        boolean distinto = !mismoPrecio(baseCarrito, baseMaestro);
        if (distinto && actualizarPrecio == null) {
            return new Resultado(true, baseCarrito, compraCarrito, false);
        }
        if (distinto && actualizarPrecio) {
            return new Resultado(false, baseMaestro, compraMaestro, true);
        }

        // Se conserva el precio del carrito; el costo solo se rellena si falta (como actualizarProducto)
        double compra = compraCarrito > 0 ? compraCarrito : compraMaestro;
        return new Resultado(false, baseCarrito, compra, false);
    }

    /** Iguales al centavo: los precios se guardan redondeados a 2 decimales. */
    public static boolean mismoPrecio(double a, double b) {
        return Math.round(a * 100.0) == Math.round(b * 100.0);
    }
}
