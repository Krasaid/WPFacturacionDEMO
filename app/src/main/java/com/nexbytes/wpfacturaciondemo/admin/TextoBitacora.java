package com.nexbytes.wpfacturaciondemo.admin;

import android.content.Context;
import android.text.SpannableStringBuilder;

import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.inventario.BitacoraRepository;
import com.nexbytes.wpfacturaciondemo.inventario.FiltroBitacora;
import com.nexbytes.wpfacturaciondemo.inventario.MovimientoMaestro;
import com.nexbytes.wpfacturaciondemo.inventario.MovimientoStock;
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

    static CharSequence producto(Context ctx, String productoId, BitacoraRepository.Catalogos c) {
        return CodigoProducto.conNombre(ctx, c.productos.get(productoId), productoId);
    }

    static String productoPlano(Context ctx, String productoId, BitacoraRepository.Catalogos c) {
        return CodigoProducto.plano(ctx, c.productos.get(productoId), productoId);
    }

    /** "Juan vendió 2 · Raqueta Finder  Cód. 7", "Admin envió 8 a RUTA 1 · Cable  Cód. 01". */
    static CharSequence frase(Context ctx, RegistroBitacora r, BitacoraRepository.Catalogos c) {
        return new SpannableStringBuilder(accion(ctx, r, c))
                .append(" · ")
                .append(producto(ctx, r, c));
    }

    /** La acción sin el producto. Las unidades van sin signo: el signo está en la cantidad de la derecha. */
    static String accion(Context ctx, RegistroBitacora r, BitacoraRepository.Catalogos c) {
        String quien = c.nombreUsuario(r);
        if (quien == null || quien.isEmpty()) quien = ctx.getString(R.string.bitacora_alguien);
        long n = Math.abs(r.variacion());
        String tipo = r.getTipo();
        String carrito = r.esBodega() ? r.getCarritoRelacionado() : r.getCarritoId();
        String nombreCarrito = carrito != null ? c.nombreCarrito(carrito) : ctx.getString(R.string.bitacora_un_carrito);
        if (MovimientoStock.VENTA.equals(tipo)) return ctx.getString(R.string.bitacora_frase_venta, quien, n);
        if (MovimientoStock.ENVIO.equals(tipo)) return ctx.getString(R.string.bitacora_frase_envio, quien, n, nombreCarrito);
        if (MovimientoStock.RETIRO.equals(tipo)) return ctx.getString(R.string.bitacora_frase_retiro, quien, n, nombreCarrito);
        if (MovimientoStock.ANULACION.equals(tipo)) {
            return r.esBodega() || r.isAlAlmacen()
                    ? ctx.getString(R.string.bitacora_frase_anulacion_bodega, quien, n, nombreCarrito)
                    : ctx.getString(R.string.bitacora_frase_anulacion, quien, n);
        }
        if (MovimientoStock.FUSION.equals(tipo)) {
            return r.getOrigenId() != null
                    ? ctx.getString(R.string.bitacora_frase_fusion_de, quien, n, productoPlano(ctx, r.getOrigenId(), c))
                    : ctx.getString(R.string.bitacora_frase_fusion_entra, quien, n);
        }
        if (MovimientoMaestro.FUSION_ENTRADA.equals(tipo)) return ctx.getString(R.string.bitacora_frase_fusion_entra, quien, n);
        if (MovimientoMaestro.FUSION_SALIDA.equals(tipo)) {
            String destino = c.fusionadoEn.get(r.getProductoId());
            return destino != null
                    ? ctx.getString(R.string.bitacora_frase_fusion_en, quien, n, productoPlano(ctx, destino, c))
                    : ctx.getString(R.string.bitacora_frase_fusion_sale, quien, n);
        }
        if (MovimientoMaestro.AGREGAR.equals(tipo)) return ctx.getString(R.string.bitacora_frase_agregar, quien, n);
        if (MovimientoMaestro.CREACION.equals(tipo)) return ctx.getString(R.string.bitacora_frase_creacion, quien, n);
        if (MovimientoMaestro.REACTIVACION.equals(tipo)) return ctx.getString(R.string.bitacora_frase_reactivacion, quien);
        return ctx.getString(R.string.bitacora_frase_otro, quien, tipo(ctx, r), n);
    }

    /** "quedaban 9, quedan 7"; con {@code conLugar}, "RUTA 1 · quedaban 9, quedan 7". */
    static String quedan(Context ctx, RegistroBitacora r, BitacoraRepository.Catalogos c, boolean conLugar) {
        String quedan = ctx.getString(R.string.bitacora_quedan, r.getAntes(), r.getDespues());
        return conLugar ? ctx.getString(R.string.bitacora_fila_lugar, lugar(ctx, r, c), quedan) : quedan;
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
