package com.nexbytes.wpfacturaciondemo.inventario;

/**
 * Un cambio de stock_almacen de un producto (inventario_maestro/{id}/movimientos/{movId}).
 * Se escribe en la misma transacción que el cambio y describe la bodega, no un carrito.
 */
public final class MovimientoMaestro {

    public static final String CREACION = "CREACION";
    public static final String REACTIVACION = "REACTIVACION";
    public static final String AGREGAR = "AGREGAR";
    public static final String ENVIO = "ENVIO";
    public static final String RETIRO = "RETIRO";
    public static final String ANULACION = "ANULACION";
    /** Unidades de bodega del duplicado que recibe el producto que se queda. */
    public static final String FUSION_ENTRADA = "FUSION_ENTRADA";
    /** Unidades de bodega que salen del duplicado hacia el producto que se queda. */
    public static final String FUSION_SALIDA = "FUSION_SALIDA";

    /** Id fijo: un producto solo se crea una vez. */
    public static final String ID_CREACION = "creacion";

    private MovimientoMaestro() {}

    /** Cantidad con signo según su efecto en la bodega: ENVIO y FUSION_SALIDA restan, el resto suma. */
    public static long cantidadConSigno(String tipo, long cantidad) {
        return ENVIO.equals(tipo) || FUSION_SALIDA.equals(tipo) ? -cantidad : cantidad;
    }
}
