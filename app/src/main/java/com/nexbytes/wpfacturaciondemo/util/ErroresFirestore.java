package com.nexbytes.wpfacturaciondemo.util;

import android.content.Context;
import android.util.Log;

import com.google.firebase.firestore.FirebaseFirestoreException;
import com.nexbytes.wpfacturaciondemo.R;

public class ErroresFirestore {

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