package com.nexbytes.wpfacturaciondemo.admin;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.Nullable;

/**
 * Envío de stock que se empezó y del que aún no se sabe el resultado: pudo haberse aplicado o no.
 * Se guarda en disco (por uid) antes de enviar, para comprobarlo aunque se cierre el diálogo o la app.
 */
public final class EnvioSinConfirmar {
    private static final String PREFS_NAME = "prefs_envio_sin_confirmar";
    private static final String KEY_UID = "uid";
    private static final String KEY_ID = "id";
    private static final String KEY_CARRITO = "carrito_id";
    private static final String KEY_PRODUCTO = "nombre_producto";
    private static final String KEY_CANTIDAD = "cantidad";

    public final String id;
    public final String carritoId;
    public final String nombreProducto;
    public final long cantidad;

    private EnvioSinConfirmar(String id, String carritoId, String nombreProducto, long cantidad) {
        this.id = id;
        this.carritoId = carritoId;
        this.nombreProducto = nombreProducto;
        this.cantidad = cantidad;
    }

    public static void guardar(Context context, String uid, String id, String carritoId,
                               String nombreProducto, long cantidad) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putString(KEY_UID, uid)
                .putString(KEY_ID, id)
                .putString(KEY_CARRITO, carritoId)
                .putString(KEY_PRODUCTO, nombreProducto)
                .putLong(KEY_CANTIDAD, cantidad)
                .apply();
    }

    /** Envío pendiente de comprobar para este usuario, o null. */
    @Nullable
    public static EnvioSinConfirmar obtener(Context context, @Nullable String uid) {
        if (uid == null) return null;
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String id = prefs.getString(KEY_ID, null);
        String carritoId = prefs.getString(KEY_CARRITO, null);
        if (id == null || carritoId == null || !uid.equals(prefs.getString(KEY_UID, null))) return null;
        return new EnvioSinConfirmar(id, carritoId, prefs.getString(KEY_PRODUCTO, ""),
                prefs.getLong(KEY_CANTIDAD, 0));
    }

    public static void limpiar(Context context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply();
    }
}
