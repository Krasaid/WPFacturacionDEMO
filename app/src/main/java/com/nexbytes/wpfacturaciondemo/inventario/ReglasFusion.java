package com.nexbytes.wpfacturaciondemo.inventario;

import androidx.annotation.Nullable;

/**
 * Qué queda en un carrito al fusionar un producto duplicado con el que se queda.
 * Sin tipos de Firestore, para probarla en la JVM.
 */
public final class ReglasFusion {

    private ReglasFusion() {}

    public enum Lado { SE_QUEDA, DUPLICADO }

    /** Precio que el admin eligió conservar en un carrito, con el valor que se le mostró. */
    public static final class Eleccion {
        private final Lado lado;
        private final double precioMostrado;

        private Eleccion(Lado lado, double precioMostrado) {
            this.lado = lado;
            this.precioMostrado = precioMostrado;
        }

        public static Eleccion seQueda(double precioMostrado) { return new Eleccion(Lado.SE_QUEDA, precioMostrado); }
        public static Eleccion duplicado(double precioMostrado) { return new Eleccion(Lado.DUPLICADO, precioMostrado); }

        public Lado getLado() { return lado; }
        public double getPrecioMostrado() { return precioMostrado; }
    }

    public static final class ResultadoCarrito {
        private final boolean requiereEleccion;
        private final boolean creaDocumento;
        private final double precioBase;
        private final double precioCompra;
        private final long antes;
        private final long despues;

        ResultadoCarrito(boolean requiereEleccion, boolean creaDocumento, double precioBase,
                         double precioCompra, long antes, long despues) {
            this.requiereEleccion = requiereEleccion;
            this.creaDocumento = creaDocumento;
            this.precioBase = precioBase;
            this.precioCompra = precioCompra;
            this.antes = antes;
            this.despues = despues;
        }

        /** Los dos tienen unidades a distinto precio y falta (o ya no vale) la elección del admin. */
        public boolean requiereEleccion() { return requiereEleccion; }
        /** El que se queda no estaba en este carrito: se crea su documento de stock. */
        public boolean isCreaDocumento() { return creaDocumento; }
        public double getPrecioBase() { return precioBase; }
        public double getPrecioCompra() { return precioCompra; }
        /** cantidad_disponible del que se queda antes y después de sumar las del duplicado. */
        public long getAntes() { return antes; }
        public long getDespues() { return despues; }
    }

    /**
     * @param existeSeQueda el que se queda ya tiene documento de stock en este carrito
     * @param baseMaestroSeQueda precios del inventario del que se queda: se usan si hay que crear su documento
     * @param eleccion respuesta del admin si los precios congelados difieren; null = aún no
     */
    public static ResultadoCarrito resolverCarrito(boolean existeSeQueda, long cantSeQueda,
                                                   double baseSeQueda, double compraSeQueda,
                                                   long cantDuplicado, double baseDuplicado, double compraDuplicado,
                                                   double baseMaestroSeQueda, double compraMaestroSeQueda,
                                                   @Nullable Eleccion eleccion) {
        if (!existeSeQueda) {
            // Se crea el doc del que se queda. Si su precio de inventario no es el que tienen hoy
            // las unidades del duplicado en este carrito, el admin elige:
            // DUPLICADO = mantener el precio actual del carrito, SE_QUEDA = precio del inventario.
            boolean distintoAlInventario = !PreciosEnvio.mismoPrecio(baseMaestroSeQueda, baseDuplicado);
            if (distintoAlInventario && cantDuplicado > 0) {
                if (eleccion != null && eleccion.lado == Lado.DUPLICADO
                        && PreciosEnvio.mismoPrecio(eleccion.precioMostrado, baseDuplicado)) {
                    double compra = compraDuplicado > 0 ? compraDuplicado : compraMaestroSeQueda;
                    return new ResultadoCarrito(false, true, baseDuplicado, compra, 0, cantDuplicado);
                }
                if (eleccion == null || eleccion.lado != Lado.SE_QUEDA
                        || !PreciosEnvio.mismoPrecio(eleccion.precioMostrado, baseMaestroSeQueda)) {
                    return new ResultadoCarrito(true, true, baseMaestroSeQueda, compraMaestroSeQueda, 0, cantDuplicado);
                }
            }
            double compra = compraMaestroSeQueda > 0 ? compraMaestroSeQueda : compraDuplicado;
            return new ResultadoCarrito(false, true, baseMaestroSeQueda, compra, 0, cantDuplicado);
        }

        long antes = cantSeQueda;
        long despues = cantSeQueda + cantDuplicado;
        boolean distinto = !PreciosEnvio.mismoPrecio(baseSeQueda, baseDuplicado);

        // Si el duplicado no aporta unidades no hay precio que decidir
        if (distinto && cantDuplicado > 0) {
            if (eleccion != null && eleccion.lado == Lado.DUPLICADO
                    && PreciosEnvio.mismoPrecio(eleccion.precioMostrado, baseDuplicado)) {
                double compra = compraDuplicado > 0 ? compraDuplicado : compraSeQueda;
                return new ResultadoCarrito(false, false, baseDuplicado, compra, antes, despues);
            }
            if (eleccion == null || eleccion.lado != Lado.SE_QUEDA
                    || !PreciosEnvio.mismoPrecio(eleccion.precioMostrado, baseSeQueda)) {
                return new ResultadoCarrito(true, false, baseSeQueda, compraSeQueda, antes, despues);
            }
        }

        double compra = compraSeQueda > 0 ? compraSeQueda : compraDuplicado;
        return new ResultadoCarrito(false, false, baseSeQueda, compra, antes, despues);
    }
}
