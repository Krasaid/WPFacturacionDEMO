package com.nexbytes.wpfacturaciondemo.catalogo;

/** Precondiciones locales de lectura; las reglas Firestore siguen siendo la autoridad final. */
public final class CatalogoAccesoLectura {
    public static final String PROYECTO_ESPERADO = "wpfacturacion-38e46";
    public enum Estado {
        PERMITIDO, SIN_ADMIN, FIREBASE_NO_DISPONIBLE, PROYECTO_INCORRECTO,
        SIN_USUARIO_FIREBASE, UID_NO_COINCIDE, USUARIO_CAMBIO
    }
    private CatalogoAccesoLectura() { }

    /** Compara identidades literalmente. No consulta Firebase ni cambia la sesion. */
    public static Estado validar(boolean sesionActiva, String rol, String uidLocal,
                                  String proyecto, String uidFirebase, String uidLectura) {
        if (!sesionActiva || !"ADMIN".equals(rol)) return Estado.SIN_ADMIN;
        if (proyecto == null) return Estado.FIREBASE_NO_DISPONIBLE;
        if (!PROYECTO_ESPERADO.equals(proyecto)) return Estado.PROYECTO_INCORRECTO;
        if (uidFirebase == null || uidFirebase.isEmpty()) return Estado.SIN_USUARIO_FIREBASE;
        if (uidLocal == null || !uidLocal.equals(uidFirebase)) return Estado.UID_NO_COINCIDE;
        if (uidLectura != null && !uidLectura.equals(uidFirebase)) return Estado.USUARIO_CAMBIO;
        return Estado.PERMITIDO;
    }
}
