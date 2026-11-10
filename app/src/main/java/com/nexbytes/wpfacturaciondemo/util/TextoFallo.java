package com.nexbytes.wpfacturaciondemo.util;

import android.content.Context;

import androidx.annotation.StringRes;

import com.google.firebase.firestore.FirebaseFirestoreException;
import com.nexbytes.wpfacturaciondemo.R;

import java.io.IOException;

/** Mensaje de una lista que no cargó, según la causa ({@link CausaFallo}). */
public final class TextoFallo {

    private TextoFallo() {}

    /**
     * Busca la causa en la cadena de la excepción (Tasks.await la envuelve en ExecutionException).
     * Sin una causa conocida, {@code generico}.
     */
    public static String deCarga(Context ctx, Throwable e, @StringRes int generico) {
        switch (causa(e)) {
            case SIN_CONEXION: return ctx.getString(R.string.carga_error_sin_conexion);
            case INDICE_CONSTRUYENDO: return ctx.getString(R.string.carga_error_indice);
            case SIN_PERMISO: return ctx.getString(R.string.carga_error_sin_permiso);
            default: return ctx.getString(generico);
        }
    }

    public static CausaFallo causa(Throwable e) {
        boolean red = false;
        for (Throwable t = e; t != null; t = t.getCause() == t ? null : t.getCause()) {
            if (t instanceof FirebaseFirestoreException) {
                FirebaseFirestoreException f = (FirebaseFirestoreException) t;
                return CausaFallo.de(f.getCode().name(), f.getMessage(), false);
            }
            if (t instanceof IOException) red = true;
        }
        return CausaFallo.de(null, null, red);
    }
}
