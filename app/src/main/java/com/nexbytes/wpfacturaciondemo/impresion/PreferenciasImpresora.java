package com.nexbytes.wpfacturaciondemo.impresion;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.Nullable;

public class PreferenciasImpresora {
    private static final String PREFS_NAME = "prefs_impresora";
    private static final String KEY_MAC = "mac_impresora";

    public static void guardarMac(Context context, String mac) {
        SharedPreferences.Editor editor = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit();
        if (mac == null) {
            editor.remove(KEY_MAC);
        } else {
            editor.putString(KEY_MAC, mac);
        }
        editor.apply();
    }

    @Nullable
    public static String obtenerMac(Context context) {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_MAC, null);
    }
}