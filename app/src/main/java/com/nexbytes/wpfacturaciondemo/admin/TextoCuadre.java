package com.nexbytes.wpfacturaciondemo.admin;

import android.content.Context;

import androidx.annotation.Nullable;

import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.inventario.BitacoraRepository;
import com.nexbytes.wpfacturaciondemo.inventario.CuadreInventario;
import com.nexbytes.wpfacturaciondemo.inventario.CuadreRepository;
import com.nexbytes.wpfacturaciondemo.inventario.FiltroBitacora;
import com.nexbytes.wpfacturaciondemo.inventario.MovimientoMaestro;
import com.nexbytes.wpfacturaciondemo.inventario.MovimientoStock;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Textos del cuadre de inventario, en frases para el admin y para compartir. */
final class TextoCuadre {

    private static final Locale ES = new Locale("es");

    private TextoCuadre() {}

    static String lugar(Context ctx, @Nullable String carritoId, BitacoraRepository.Catalogos c) {
        return TextoBitacora.lugar(ctx, carritoId, c);
    }

    /** "del 4 al 10 de noviembre", "el 4 de noviembre" o "del 28 de octubre al 3 de noviembre". */
    static String rango(Context ctx, Date desde, @Nullable Date hasta) {
        Date ultimo = hasta != null ? new Date(hasta.getTime() - 1) : new Date();
        Calendar a = Calendar.getInstance();
        a.setTime(desde);
        Calendar b = Calendar.getInstance();
        b.setTime(ultimo);
        String mesB = new SimpleDateFormat("MMMM", ES).format(ultimo);
        if (a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)) {
            return ctx.getString(R.string.cuadre_rango_un_dia, a.get(Calendar.DAY_OF_MONTH), mesB);
        }
        if (a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.MONTH) == b.get(Calendar.MONTH)) {
            return ctx.getString(R.string.cuadre_rango_mismo_mes, a.get(Calendar.DAY_OF_MONTH),
                    b.get(Calendar.DAY_OF_MONTH), mesB);
        }
        SimpleDateFormat diaMes = new SimpleDateFormat("d 'de' MMMM", ES);
        return ctx.getString(R.string.cuadre_rango, diaMes.format(desde), diaMes.format(ultimo));
    }

    /** "RUTA 1, del 4 al 10 de noviembre: 23 productos cuadran, 1 tiene diferencia". */
    static String resumen(Context ctx, CuadreRepository.Resultado r) {
        String lugar = lugar(ctx, r.carritoId, r.catalogos);
        String rango = rango(ctx, r.desde, r.hasta);
        String cuadran = ctx.getResources().getQuantityString(R.plurals.cuadre_cuadran, r.cuadran(), r.cuadran());
        String diferencia = r.conDiferencia() == 0 ? ctx.getString(R.string.cuadre_ninguna_diferencia)
                : ctx.getResources().getQuantityString(R.plurals.cuadre_con_diferencia, r.conDiferencia(), r.conDiferencia());
        if (r.sinReferencia() == 0) return ctx.getString(R.string.cuadre_resumen, lugar, rango, cuadran, diferencia);
        String sinRef = ctx.getResources().getQuantityString(R.plurals.cuadre_sin_referencia,
                r.sinReferencia(), r.sinReferencia());
        return ctx.getString(R.string.cuadre_resumen_sin_referencia, lugar, rango, cuadran, diferencia, sinRef);
    }

    static String cuentas(Context ctx, CuadreInventario.Fila f, boolean bodega) {
        return ctx.getString(bodega ? R.string.cuadre_cuentas_bodega : R.string.cuadre_cuentas,
                f.inicial, f.recibido, f.vendido, f.anulado, f.retirado, f.deberia, f.hay);
    }

    /** Nota de dónde salió el Inicial y de los fusionados; null si no hace falta. */
    @Nullable
    static String nota(Context ctx, CuadreInventario.Fila f, BitacoraRepository.Catalogos c) {
        List<String> partes = new ArrayList<>();
        if (f.fuenteInicial == CuadreInventario.FuenteInicial.MOVIMIENTO_ANTERIOR && f.fechaReferencia != null) {
            partes.add(ctx.getString(R.string.cuadre_nota_anterior, TextoBitacora.fechaHora(f.fechaReferencia)));
        } else if (f.fuenteInicial == CuadreInventario.FuenteInicial.CALCULADO) {
            partes.add(ctx.getString(R.string.cuadre_nota_calculado));
        }
        if (!f.fusionados.isEmpty()) {
            List<String> nombres = new ArrayList<>();
            List<String> ids = new ArrayList<>(f.fusionados);
            Collections.sort(ids);
            for (String id : ids) nombres.add(TextoBitacora.productoPlano(ctx, id, c));
            partes.add(ctx.getString(R.string.cuadre_nota_fusion, String.join(", ", nombres)));
        }
        if (!f.hayEsActual) partes.add(ctx.getString(R.string.cuadre_nota_hay_calculado));
        return partes.isEmpty() ? null : String.join("\n", partes);
    }

    static String estado(Context ctx, CuadreInventario.Fila f) {
        if (!f.tieneReferencia()) return ctx.getString(R.string.cuadre_sin_referencia_marca);
        if (f.tieneDiferencia()) return ctx.getString(R.string.cuadre_diferencia, f.diferencia());
        return ctx.getString(R.string.cuadre_cuadra);
    }

    /** "Juan vendió 2 · ticket #A1B2C3 · 05/11/2026 10:15". */
    static String operacion(Context ctx, CuadreInventario.Evento e, boolean bodega) {
        String quien = e.quien != null && !e.quien.isEmpty() ? e.quien : "—";
        long q = Math.abs(e.efecto);
        String cuando = TextoBitacora.fechaHora(e.fecha);
        String ticket = e.ventaId != null ? ticket(e.ventaId) : "";
        switch (e.clase) {
            case VENTA:
                return ctx.getString(e.anulada ? R.string.cuadre_op_venta_anulada : R.string.cuadre_op_venta,
                        quien, q, ticket, cuando);
            case ANULACION:
                return e.ventaId != null
                        ? ctx.getString(R.string.cuadre_op_anulacion, quien, q, ticket, cuando)
                        : ctx.getString(R.string.cuadre_op_anulacion_bodega, quien, q, ticket, cuando);
            case FUSION:
                return ctx.getString(e.efecto >= 0 ? R.string.cuadre_op_fusion_entra : R.string.cuadre_op_fusion_sale,
                        quien, q, cuando);
            default:
                break;
        }
        String tipo = e.tipo != null ? e.tipo : "";
        if (bodega) {
            if (MovimientoMaestro.AGREGAR.equals(tipo)) return ctx.getString(R.string.cuadre_op_agregar, quien, q, cuando);
            if (MovimientoMaestro.CREACION.equals(tipo)) return ctx.getString(R.string.cuadre_op_creacion, quien, q, cuando);
            if (MovimientoMaestro.REACTIVACION.equals(tipo)) {
                return ctx.getString(R.string.cuadre_op_reactivacion, quien, e.efecto, cuando);
            }
            if (MovimientoMaestro.ENVIO.equals(tipo)) return ctx.getString(R.string.cuadre_op_envio_bodega, quien, q, cuando);
            return ctx.getString(R.string.cuadre_op_retiro_bodega, quien, q, cuando);
        }
        if (MovimientoStock.ENVIO.equals(tipo)) return ctx.getString(R.string.cuadre_op_envio, quien, q, cuando);
        return ctx.getString(R.string.cuadre_op_retiro, quien, q, cuando);
    }

    static String finalDeFila(Context ctx, CuadreInventario.Fila f) {
        if (!f.tieneReferencia()) return ctx.getString(R.string.cuadre_final_sin_referencia);
        long d = f.diferencia();
        if (d < 0) return ctx.getString(R.string.cuadre_final_faltan, f.deberia, f.hay, -d);
        if (d > 0) return ctx.getString(R.string.cuadre_final_sobran, f.deberia, f.hay, d);
        return ctx.getString(R.string.cuadre_final_cuadra, f.deberia, f.hay);
    }

    /** Los primeros 6 caracteres del id de la venta, en mayúsculas. */
    static String ticket(String ventaId) {
        return ventaId.substring(0, Math.min(6, ventaId.length())).toUpperCase(Locale.ROOT);
    }

    /** Texto para compartir por el selector de Android. */
    static String compartir(Context ctx, CuadreRepository.Resultado r) {
        StringBuilder sb = new StringBuilder();
        sb.append(ctx.getString(R.string.cuadre_compartir_titulo, lugar(ctx, r.carritoId, r.catalogos),
                rango(ctx, r.desde, r.hasta))).append('\n');
        String resumen = resumen(ctx, r);
        sb.append(resumen.substring(resumen.indexOf(':') + 1).trim()).append('\n');
        List<String> diferencias = new ArrayList<>();
        List<String> cuadran = new ArrayList<>();
        List<String> sinRef = new ArrayList<>();
        for (CuadreInventario.Fila f : r.filas) {
            String producto = TextoBitacora.productoPlano(ctx, f.productoId, r.catalogos);
            if (f.tieneDiferencia()) {
                diferencias.add(ctx.getString(R.string.cuadre_compartir_fila_diferencia, producto, f.deberia, f.hay,
                        f.diferencia()));
            } else if (f.tieneReferencia()) {
                cuadran.add(ctx.getString(R.string.cuadre_compartir_fila, producto, f.hay));
            } else {
                sinRef.add(ctx.getString(R.string.cuadre_compartir_fila, producto, f.hay));
            }
        }
        seccion(sb, ctx.getString(R.string.cuadre_compartir_con_diferencia), diferencias);
        seccion(sb, ctx.getString(R.string.cuadre_compartir_cuadran), cuadran);
        seccion(sb, ctx.getString(R.string.cuadre_compartir_sin_referencia), sinRef);
        return sb.toString().trim();
    }

    private static void seccion(StringBuilder sb, String titulo, List<String> filas) {
        if (filas.isEmpty()) return;
        sb.append('\n').append(titulo).append('\n');
        for (String f : filas) sb.append(f).append('\n');
    }

    /** "4 nov", para el chip de fechas. */
    static String diaCorto(Date fecha) {
        return new SimpleDateFormat("d MMM", ES).format(fecha).replace(".", "");
    }

    /** Últimos 7 días, como el resto del panel. */
    static Date desdePorDefecto() {
        return FiltroBitacora.porDefecto(new Date()).desde;
    }
}
