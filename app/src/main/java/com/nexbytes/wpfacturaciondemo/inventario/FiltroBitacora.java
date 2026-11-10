package com.nexbytes.wpfacturaciondemo.inventario;

import androidx.annotation.Nullable;

import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.List;

/**
 * Criterios del panel de bitácora. Lo que la consulta no puede filtrar en el servidor se filtra aquí
 * con {@link #acepta}, que repite todos los criterios.
 */
public final class FiltroBitacora {

    /** Una baja de esta cantidad o más se resalta y la toma "Solo bajas grandes". */
    public static final long BAJA_GRANDE = 5;
    public static final int DIAS_POR_DEFECTO = 7;

    /** Tipos como los ve el admin. Fusión junta la de carrito y la entrada y salida de bodega. */
    public enum Tipo {
        VENTA(MovimientoStock.VENTA),
        ANULACION(MovimientoStock.ANULACION),
        ENVIO(MovimientoStock.ENVIO),
        RETIRO(MovimientoStock.RETIRO),
        AGREGAR(MovimientoMaestro.AGREGAR),
        CREACION(MovimientoMaestro.CREACION),
        REACTIVACION(MovimientoMaestro.REACTIVACION),
        FUSION(MovimientoStock.FUSION, MovimientoMaestro.FUSION_ENTRADA, MovimientoMaestro.FUSION_SALIDA);

        private final List<String> guardados;

        Tipo(String... guardados) {
            this.guardados = Collections.unmodifiableList(Arrays.asList(guardados));
        }

        /** Valores de "tipo" en los documentos. */
        public List<String> guardados() { return guardados; }

        @Nullable
        public static Tipo de(String guardado) {
            for (Tipo t : values()) if (t.guardados.contains(guardado)) return t;
            return null;
        }
    }

    /** Tipos que puede tener un movimiento de la bodega (MovimientoMaestro). */
    public static final List<String> TIPOS_BODEGA = Collections.unmodifiableList(Arrays.asList(
            MovimientoMaestro.CREACION, MovimientoMaestro.REACTIVACION, MovimientoMaestro.AGREGAR,
            MovimientoMaestro.ENVIO, MovimientoMaestro.RETIRO, MovimientoMaestro.ANULACION,
            MovimientoMaestro.FUSION_ENTRADA, MovimientoMaestro.FUSION_SALIDA));

    public enum Lugar { TODOS, BODEGA, CARRITO }

    @Nullable public final String productoId;
    public final Lugar lugar;
    @Nullable public final String carritoId;
    @Nullable public final String uid;
    @Nullable public final Tipo tipo;
    /** Desde (incluido). */
    public final Date desde;
    /** Hasta (excluido); null es sin límite. */
    @Nullable public final Date hasta;
    public final boolean soloBajasGrandes;

    public FiltroBitacora(@Nullable String productoId, Lugar lugar, @Nullable String carritoId, @Nullable String uid,
                          @Nullable Tipo tipo, Date desde, @Nullable Date hasta, boolean soloBajasGrandes) {
        this.productoId = productoId;
        this.lugar = lugar == Lugar.CARRITO && carritoId == null ? Lugar.TODOS : lugar;
        this.carritoId = this.lugar == Lugar.CARRITO ? carritoId : null;
        this.uid = uid;
        this.tipo = tipo;
        this.desde = desde;
        this.hasta = hasta;
        this.soloBajasGrandes = soloBajasGrandes;
    }

    /** Últimos 7 días (hoy y los 6 anteriores), sin otros criterios. */
    public static FiltroBitacora porDefecto(Date ahora) {
        return new FiltroBitacora(null, Lugar.TODOS, null, null, null,
                inicioDelDia(ahora, -(DIAS_POR_DEFECTO - 1)), null, false);
    }

    public FiltroBitacora conBajasGrandes(boolean activar) {
        return new FiltroBitacora(productoId, lugar, carritoId, uid, tipo, desde, hasta, activar);
    }

    public static boolean esBajaGrande(RegistroBitacora r) {
        return r.variacion() <= -BAJA_GRANDE;
    }

    public boolean acepta(RegistroBitacora r) {
        if (productoId != null && !productoId.equals(r.getProductoId())) return false;
        if (lugar == Lugar.BODEGA && !r.esBodega()) return false;
        if (lugar == Lugar.CARRITO && !carritoId.equals(r.getCarritoId())) return false;
        if (uid != null && !uid.equals(r.getUid())) return false;
        if (tipo != null && !tipo.guardados().contains(r.getTipo())) return false;
        Date fecha = r.getFecha();
        if (fecha == null || fecha.before(desde)) return false;
        if (hasta != null && !fecha.before(hasta)) return false;
        return !soloBajasGrandes || esBajaGrande(r);
    }

    /** 00:00 del día de {@code fecha} más {@code dias} (zona del teléfono). */
    public static Date inicioDelDia(Date fecha, int dias) {
        Calendar c = Calendar.getInstance();
        c.setTime(fecha);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        c.add(Calendar.DAY_OF_MONTH, dias);
        return c.getTime();
    }
}
