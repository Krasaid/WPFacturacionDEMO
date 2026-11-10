package com.nexbytes.wpfacturaciondemo.inventario;

import androidx.annotation.Nullable;

import java.util.Date;

/**
 * Un movimiento de la bitácora, de la bodega (inventario_maestro/{id}/movimientos) o de un carrito
 * (carritos/{c}/movimientos), con los datos que muestra y filtra el panel de bitácora. Solo lectura:
 * los documentos son inmutables.
 */
public final class RegistroBitacora {

    private final String id;
    @Nullable private final String carritoId;
    private final String productoId;
    @Nullable private final String nombreProducto;
    private final String tipo;
    private final long cantidad;
    private final long antes;
    private final long despues;
    @Nullable private final String uid;
    @Nullable private final String nombreUsuario;
    @Nullable private final String ref;
    @Nullable private final Date fecha;
    @Nullable private final Long appVersion;
    @Nullable private final String appVersionName;
    private final boolean alAlmacen;
    @Nullable private final String origenId;
    @Nullable private final String carritoRelacionado;

    /**
     * @param carritoId          carrito de la bitácora; null si es la bitácora de la bodega
     * @param carritoRelacionado en la bodega, el carrito de un envío, retiro o anulación (carrito_id)
     */
    public RegistroBitacora(String id, @Nullable String carritoId, String productoId,
                            @Nullable String nombreProducto, String tipo, long cantidad, long antes, long despues,
                            @Nullable String uid, @Nullable String nombreUsuario, @Nullable String ref,
                            @Nullable Date fecha, @Nullable Long appVersion, @Nullable String appVersionName,
                            boolean alAlmacen, @Nullable String origenId, @Nullable String carritoRelacionado) {
        this.id = id;
        this.carritoId = carritoId;
        this.productoId = productoId;
        this.nombreProducto = nombreProducto;
        this.tipo = tipo != null ? tipo : "";
        this.cantidad = cantidad;
        this.antes = antes;
        this.despues = despues;
        this.uid = uid;
        this.nombreUsuario = nombreUsuario;
        this.ref = ref;
        this.fecha = fecha;
        this.appVersion = appVersion;
        this.appVersionName = appVersionName;
        this.alAlmacen = alAlmacen;
        this.origenId = origenId;
        this.carritoRelacionado = carritoRelacionado;
    }

    public String getId() { return id; }
    /** Null en la bitácora de la bodega. */
    @Nullable public String getCarritoId() { return carritoId; }
    public boolean esBodega() { return carritoId == null; }
    public String getProductoId() { return productoId; }
    @Nullable public String getNombreProducto() { return nombreProducto; }
    public String getTipo() { return tipo; }
    public long getCantidad() { return cantidad; }
    public long getAntes() { return antes; }
    public long getDespues() { return despues; }
    @Nullable public String getUid() { return uid; }
    /** Nombre guardado en el movimiento (solo los de carrito lo tienen). */
    @Nullable public String getNombreUsuario() { return nombreUsuario; }
    @Nullable public String getRef() { return ref; }
    @Nullable public Date getFecha() { return fecha; }
    /** versionCode de la app que lo escribió; null en los anteriores a la v2. */
    @Nullable public Long getAppVersion() { return appVersion; }
    /** versionName guardado en el movimiento (desde la 2.1.0). */
    @Nullable public String getAppVersionName() { return appVersionName; }
    /** Anulación en la bitácora de un carrito que devolvió las unidades a la bodega. */
    public boolean isAlAlmacen() { return alAlmacen; }
    /** En una fusión de carrito: el producto duplicado que se unificó en este. */
    @Nullable public String getOrigenId() { return origenId; }
    @Nullable public String getCarritoRelacionado() { return carritoRelacionado; }

    /** Efecto en el stock donde se registró: positivo entra, negativo sale. */
    public long variacion() {
        return despues - antes;
    }

    /**
     * Envío, retiro o anulación devuelta a la bodega: tiene un movimiento gemelo, con el mismo id, en
     * la bodega o en el carrito. Los anteriores a la v2 no lo tienen: la bodega no llevaba bitácora.
     */
    public boolean tieneContraparte() {
        if (MovimientoStock.ENVIO.equals(tipo) || MovimientoStock.RETIRO.equals(tipo)) return true;
        return MovimientoStock.ANULACION.equals(tipo) && (alAlmacen || esBodega());
    }

    /** Dónde está el gemelo: el carrito si este es de la bodega; null (la bodega) si es de un carrito. */
    @Nullable public String carritoDeLaContraparte() {
        return esBodega() ? carritoRelacionado : null;
    }

    /** Venta o anulación con su id de venta. */
    public boolean tieneFactura() {
        return ref != null && !ref.isEmpty()
                && (MovimientoStock.VENTA.equals(tipo) || MovimientoStock.ANULACION.equals(tipo));
    }
}
