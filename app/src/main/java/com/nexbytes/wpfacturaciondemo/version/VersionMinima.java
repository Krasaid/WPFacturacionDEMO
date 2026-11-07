package com.nexbytes.wpfacturaciondemo.version;

/** Decide si una versión de la app ya no se puede usar. */
public final class VersionMinima {

    private VersionMinima() {}

    /** Solo bloquea un número mayor que la versión instalada: cualquier otro valor deja pasar. */
    public static boolean debeBloquear(int versionApp, Object versionMinima) {
        return versionMinima instanceof Number
                && versionApp < ((Number) versionMinima).doubleValue();
    }
}
