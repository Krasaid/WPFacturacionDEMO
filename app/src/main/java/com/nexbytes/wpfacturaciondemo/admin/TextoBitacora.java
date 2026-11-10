package com.nexbytes.wpfacturaciondemo.admin;

import android.content.Context;

import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.inventario.BitacoraRepository;
import com.nexbytes.wpfacturaciondemo.inventario.FiltroBitacora;
import com.nexbytes.wpfacturaciondemo.inventario.MovimientoMaestro;
import com.nexbytes.wpfacturaciondemo.inventario.RegistroBitacora;
import com.nexbytes.wpfacturaciondemo.inventario.VersionApp;
import com.nexbytes.wpfacturaciondemo.util.CodigoProducto;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Textos del panel de bitácora. */
final class TextoBitacora {

    private TextoBitacora() {}

    static String fechaHora(@Nullable Date fecha) {
        return fecha != null ? new SimpleDateFormat("dd/MM/yyyy HH:mm", new Locale("es")).format(fecha) : "";
    }

    static String fecha(Date fecha) {
        return new SimpleDateFormat("dd/MM/yyyy", new Locale("es")).format(fecha);
    }

    static String tipo(Context ctx, RegistroBitacora r) {
        if (MovimientoMaestro.FUSION_ENTRADA.equals(r.getTipo())) return ctx.getString(R.string.bitacora_tipo_fusion_entrada);
        if (MovimientoMaestro.FUSION_SALIDA.equals(r.getTipo())) return ctx.getString(R.string.bitacora_tipo_fusion_salida);
        FiltroBitacora.Tipo t = FiltroBitacora.Tipo.de(r.getTipo());
        return t != null ? tipo(ctx, t) : r.getTipo();
    }

    static String tipo(Context ctx, FiltroBitacora.Tipo t) {
        return ctx.getString(etiqueta(t));
    }

    @StringRes
    private static int etiqueta(FiltroBitacora.Tipo t) {
        switch (t) {
            case VENTA: return R.string.bitacora_tipo_venta;
            case ANULACION: return R.string.bitacora_tipo_anulacion;
            case ENVIO: return R.string.bitacora_tipo_envio;
            case RETIRO: return R.string.bitacora_tipo_retiro;
            case AGREGAR: return R.string.bitacora_tipo_agregar;
            case CREACION: return R.string.bitacora_tipo_creacion;
            case REACTIVACION: return R.string.bitacora_tipo_reactivacion;
            default: return R.string.bitacora_tipo_fusion;
        }
    }

    /** "Bodega", el nombre del carrito, o "Bodega (desde carrito)" para una anulación devuelta al almacén. */
    static String lugar(Context ctx, RegistroBitacora r, BitacoraRepository.Catalogos c) {
        if (r.esBodega()) return ctx.getString(R.string.bitacora_bodega);
        if (r.isAlAlmacen()) return ctx.getString(R.string.bitacora_lugar_desde_carrito, c.nombreCarrito(r.getCarritoId()));
        return c.nombreCarrito(r.getCarritoId());
    }

    static String lugar(Context ctx, @Nullable String carritoId, BitacoraRepository.Catalogos c) {
        return carritoId == null ? ctx.getString(R.string.bitacora_bodega) : c.nombreCarrito(carritoId);
    }

    static CharSequence producto(Context ctx, RegistroBitacora r, BitacoraRepository.Catalogos c) {
        return CodigoProducto.conNombre(ctx, c.nombreProducto(r), r.getProductoId());
    }

    static String productoPlano(Context ctx, String productoId, BitacoraRepository.Catalogos c) {
        return CodigoProducto.plano(ctx, c.productos.get(productoId), productoId);
    }

    /**
     * Versión que escribió el movimiento: el nombre guardado, el de la tabla de VersionApp o
     * "versión N"; sin código, "anterior a v2". Nunca vacío.
     */
    static String version(Context ctx, RegistroBitacora r) {
        Long codigo = r.getAppVersion();
        String nombre = VersionApp.nombre(codigo, r.getAppVersionName());
        if (nombre != null) return ctx.getString(R.string.bitacora_version, nombre);
        if (codigo == null) return ctx.getString(R.string.bitacora_version_anterior);
        return ctx.getString(R.string.bitacora_version_codigo, codigo);
    }
}
