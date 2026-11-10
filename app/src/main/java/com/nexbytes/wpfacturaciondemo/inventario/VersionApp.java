package com.nexbytes.wpfacturaciondemo.inventario;

import androidx.annotation.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * Nombre de la versión que escribió un movimiento. Desde la 2.1.0 cada movimiento guarda
 * app_version_name; los de la 2.0.0 solo guardan el código, y para ellos queda esta tabla, que ya no
 * hace falta ampliar.
 */
public final class VersionApp {

    private static final Map<Long, String> ANTERIORES_AL_NOMBRE = new HashMap<>();

    static {
        ANTERIORES_AL_NOMBRE.put(2L, "2.0.0");
    }

    private VersionApp() {}

    /** El nombre guardado; si no hay, el de la tabla; null si el código tampoco está en la tabla. */
    @Nullable
    public static String nombre(@Nullable Long codigo, @Nullable String guardado) {
        if (guardado != null && !guardado.trim().isEmpty()) return guardado.trim();
        return codigo != null ? ANTERIORES_AL_NOMBRE.get(codigo) : null;
    }
}
