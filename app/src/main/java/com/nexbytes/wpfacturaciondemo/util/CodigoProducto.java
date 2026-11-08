package com.nexbytes.wpfacturaciondemo.util;

import android.content.Context;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.nexbytes.wpfacturaciondemo.R;

/**
 * El código del producto junto a su nombre, para distinguir productos con el mismo nombre ("01" y
 * "1" son distintos). El código se muestra tal cual, sin normalizar.
 */
public final class CodigoProducto {

    private static final float TAMANO_CODIGO = 0.8f;

    private CodigoProducto() {}

    /** "Nombre  Cód. X", con el código más chico y en gris. Para listas y selectores. */
    public static CharSequence conNombre(Context context, @Nullable String nombre, @Nullable String codigo) {
        if (vacio(codigo)) return nombre != null ? nombre : "";
        String etiqueta = texto(context, codigo);
        if (vacio(nombre) || nombre.equals(codigo)) return etiqueta;
        SpannableStringBuilder sb = new SpannableStringBuilder(nombre).append("  ");
        int inicio = sb.length();
        sb.append(etiqueta);
        sb.setSpan(new RelativeSizeSpan(TAMANO_CODIGO), inicio, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.setSpan(new ForegroundColorSpan(ContextCompat.getColor(context, R.color.gris_texto_secundario)),
                inicio, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return sb;
    }

    /** "Nombre (Cód. X)" en texto plano. Para títulos y mensajes. */
    public static String plano(Context context, @Nullable String nombre, @Nullable String codigo) {
        if (vacio(codigo)) return nombre != null ? nombre : "";
        if (vacio(nombre) || nombre.equals(codigo)) return texto(context, codigo);
        return context.getString(R.string.producto_con_codigo, nombre, codigo);
    }

    /** "Línea · Cód. X". Para la línea secundaria cuando el nombre se recorta. */
    public static String conLinea(Context context, String linea, @Nullable String codigo) {
        if (vacio(codigo)) return linea;
        return context.getString(R.string.linea_con_codigo, linea, texto(context, codigo));
    }

    /** "Cód. X". */
    public static String texto(Context context, String codigo) {
        return context.getString(R.string.codigo_producto, codigo);
    }

    private static boolean vacio(@Nullable String s) {
        return s == null || s.trim().isEmpty();
    }
}
