package com.nexbytes.wpfacturaciondemo.util;

import android.content.Context;
import android.util.Log;

import com.google.firebase.firestore.FirebaseFirestoreException;
import com.nexbytes.wpfacturaciondemo.R;

public class ErroresFirestore {

    /**
     * Rechazos de una transacción que seguro no escribieron nada: permiso denegado, datos inválidos,
     * stock insuficiente o documento inexistente. Con cualquier otro error (o una excepción que no es
     * de Firestore) el commit pudo llegar al servidor: el SDK se rinde con el código del último
     * intento, que no tiene por qué ser de red. Quien reintente debe usar el mismo id de operación.
     */
    public static boolean esRechazoDefinitivo(Exception e) {
        if (!(e instanceof FirebaseFirestoreException)) return false;
        switch (((FirebaseFirestoreException) e).getCode()) {
            case OUT_OF_RANGE:
            case NOT_FOUND:
            case PERMISSION_DENIED:
            case INVALID_ARGUMENT:
                return true;
            default:
                return false;
        }
    }

    public static String traducir(Context context, Exception e) {
        if (e instanceof FirebaseFirestoreException) {
            FirebaseFirestoreException.Code codigo = ((FirebaseFirestoreException) e).getCode();

            switch (codigo) {
                case PERMISSION_DENIED:
                    return context.getString(R.string.error_sin_permisos);
                case UNAVAILABLE:
                    String tMsg = e.getMessage() != null ? e.getMessage() : "";
                    if (tMsg.contains("transaction") || tMsg.contains("Transaction")) {
                        return context.getString(R.string.error_sin_conexion_transaccion);
                    }
                    return context.getString(R.string.error_sin_conexion);
                case FAILED_PRECONDITION:
                    String msg = e.getMessage() != null ? e.getMessage() : "";
                    if (msg.contains("currently building")) {
                        return context.getString(R.string.error_indice_construyendo);
                    }
                    if (Config.DEBUG) Log.e("WP_FIRESTORE", "Falta un índice: " + msg);
                    return context.getString(R.string.error_configuracion);
                case DEADLINE_EXCEEDED:
                    return context.getString(R.string.error_tiempo_agotado);
                default:
                    return context.getString(R.string.error_generico);
            }
        }
        return context.getString(R.string.error_generico);
    }
}