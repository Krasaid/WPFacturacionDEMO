package com.nexbytes.wpfacturaciondemo.inventario;

import androidx.annotation.Nullable;

import java.util.Date;
import java.util.Locale;

/**
 * Un cambio de stock de un producto en un carrito (carritos/{id}/movimientos/{movId}).
 * Se escribe en la misma transacción que el cambio: si la transacción falla, no queda movimiento.
 */
public class MovimientoStock {

    public static final String VENTA = "VENTA";
    public static final String ANULACION = "ANULACION";
    public static final String ENVIO = "ENVIO";
    public static final String RETIRO = "RETIRO";
    /** Unidades de un producto duplicado que pasan al que se queda (revisión de duplicados). */
    public static final String FUSION = "FUSION";

    private final String tipo;
    private final String productoId;
    private final String nombreProducto;
    private final long cantidad;
    private final long antes;
    private final long despues;
    private final String uid;
    private final String nombre;
    private final String ref;
    private final Date fecha;
    private final boolean alAlmacen;
    private final boolean precioCambiado;
    private final double precioAnterior;
    private final double precioNuevo;
    private final boolean descuentoCambiado;
    private final long descuentoAnterior;
    private final long descuentoNuevo;
    private final String origenId;
    private final String origenNombre;

    public MovimientoStock(String tipo, String productoId, String nombreProducto, long cantidad,
                           long antes, long despues, String uid, String nombre, @Nullable String ref,
                           @Nullable Date fecha, boolean alAlmacen,
                           boolean precioCambiado, double precioAnterior, double precioNuevo,
                           boolean descuentoCambiado, long descuentoAnterior, long descuentoNuevo,
                           @Nullable String origenId, @Nullable String origenNombre) {
        this.tipo = tipo;
        this.productoId = productoId;
        this.nombreProducto = nombreProducto;
        this.cantidad = cantidad;
        this.antes = antes;
        this.despues = despues;
        this.uid = uid;
        this.nombre = nombre;
        this.ref = ref;
        this.fecha = fecha;
        this.alAlmacen = alAlmacen;
        this.precioCambiado = precioCambiado;
        this.precioAnterior = precioAnterior;
        this.precioNuevo = precioNuevo;
        this.descuentoCambiado = descuentoCambiado;
        this.descuentoAnterior = descuentoAnterior;
        this.descuentoNuevo = descuentoNuevo;
        this.origenId = origenId;
        this.origenNombre = origenNombre;
    }

    public String getTipo() { return tipo; }
    public String getProductoId() { return productoId; }
    public String getNombreProducto() { return nombreProducto; }
    public long getCantidad() { return cantidad; }
    public long getAntes() { return antes; }
    public long getDespues() { return despues; }
    public String getUid() { return uid; }
    public String getNombre() { return nombre; }
    @Nullable public String getRef() { return ref; }
    @Nullable public Date getFecha() { return fecha; }
    /** Anulación de un producto ya retirado: antes/después son del almacén, no del carrito. */
    public boolean isAlAlmacen() { return alAlmacen; }
    /** Envío en el que el admin cambió el precio base congelado del carrito al del inventario. */
    public boolean isPrecioCambiado() { return precioCambiado; }
    public double getPrecioAnterior() { return precioAnterior; }
    public double getPrecioNuevo() { return precioNuevo; }
    /** Envío que cambió el descuento_max del carrito (se copia siempre del inventario). */
    public boolean isDescuentoCambiado() { return descuentoCambiado; }
    public long getDescuentoAnterior() { return descuentoAnterior; }
    public long getDescuentoNuevo() { return descuentoNuevo; }
    /** En una FUSION: id y nombre del producto duplicado que se unificó en este. */
    @Nullable public String getOrigenId() { return origenId; }
    @Nullable public String getOrigenNombre() { return origenNombre; }

    /** Cantidad con signo según su efecto en el carrito: VENTA y RETIRO restan, el resto suma. */
    public static long cantidadConSigno(String tipo, long cantidad) {
        return VENTA.equals(tipo) || RETIRO.equals(tipo) ? -cantidad : cantidad;
    }

    /** Id fijo del movimiento de una venta: el mismo en cada reintento de la transacción. */
    public static String idVenta(String ventaId, int indice) {
        return ventaId + "_venta_" + String.format(Locale.US, "%03d", indice);
    }

    /** Id fijo del movimiento de una fusión en un carrito: el mismo en cada reintento. */
    public static String idFusion(String operacionId, String carritoId) {
        return operacionId + "_fusion_" + carritoId;
    }

    /** Id fijo del RETIRO de 0 unidades que deja la baja de un producto en un carrito. */
    public static String idBaja(String operacionId, String carritoId) {
        return operacionId + "_baja_" + carritoId;
    }

    /** Id fijo del movimiento de una anulación (una venta solo se anula una vez). */
    public static String idAnulacion(String ventaId, int indice) {
        return ventaId + "_anulacion_" + String.format(Locale.US, "%03d", indice);
    }
}
