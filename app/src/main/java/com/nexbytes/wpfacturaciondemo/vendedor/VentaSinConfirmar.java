package com.nexbytes.wpfacturaciondemo.vendedor;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.Nullable;

/**
 * Id de una venta cuyo cobro terminó sin confirmar (cualquier error salvo un rechazo definitivo): pudo haberse guardado o no.
 * Se guarda en disco (por uid) para comprobarlo aunque el vendedor cambie de pantalla o cierre la app.
 */
public class VentaSinConfirmar {
    private static final String PREFS_NAME = "prefs_venta_sin_confirmar";
    private static final String KEY_VENTA_ID = "venta_id";
    private static final String KEY_UID = "uid";

    public static void guardar(Context context, String uid, String ventaId) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putString(KEY_UID, uid)
                .putString(KEY_VENTA_ID, ventaId)
                .apply();
    }

    /** Id pendiente de comprobar para este usuario, o null. */
    @Nullable
    public static String obtener(Context context, @Nullable String uid) {
        if (uid == null) return null;
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return uid.equals(prefs.getString(KEY_UID, null)) ? prefs.getString(KEY_VENTA_ID, null) : null;
    }

    public static void limpiar(Context context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply();
    }
}
