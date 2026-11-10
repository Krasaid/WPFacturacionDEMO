package com.nexbytes.wpfacturaciondemo.util;

import androidx.annotation.Nullable;

import com.google.firebase.crashlytics.FirebaseCrashlytics;
import com.nexbytes.wpfacturaciondemo.BuildConfig;

/**
 * Datos que acompañan un fallo en Crashlytics. Solo en release (BuildConfig.REPORTAR_FALLOS; el
 * manifiesto además desactiva la recolección en debug). Solo se envían la versión, el rol, el id
 * del carrito y el uid: nunca el PIN, el usuario con el que se entra, nombres ni datos de ventas.
 * Ver docs/crashlytics.md.
 */
public final class ReporteFallos {

    private ReporteFallos() {}

    /** Al arrancar la app. */
    public static void configurar() {
        if (!BuildConfig.REPORTAR_FALLOS) return;
        FirebaseCrashlytics.getInstance().setCustomKey("app_version",
                BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")");
    }

    public static void alIniciarSesion(@Nullable String uid, @Nullable String rol, @Nullable String carritoId) {
        if (!BuildConfig.REPORTAR_FALLOS) return;
        FirebaseCrashlytics crashlytics = FirebaseCrashlytics.getInstance();
        crashlytics.setUserId(uid != null ? uid : "");
        crashlytics.setCustomKey("rol", rol != null ? rol : "");
        crashlytics.setCustomKey("carrito", carritoId != null ? carritoId : "");
    }

    public static void alCerrarSesion() {
        alIniciarSesion(null, null, null);
    }
}
