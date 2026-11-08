package com.nexbytes.wpfacturaciondemo.admin;

import android.content.Context;

import androidx.appcompat.app.AlertDialog;

import com.nexbytes.wpfacturaciondemo.R;

/** Último paso antes de mover stock: nombra producto y carrito para que un selector cambiado se note (F7). */
final class ConfirmarEnvio {

    private ConfirmarEnvio() {}

    static void mostrar(Context context, long cantidad, String producto, String carrito, Runnable alConfirmar) {
        new AlertDialog.Builder(context)
                .setTitle(R.string.confirmar_envio_titulo)
                .setMessage(context.getString(R.string.confirmar_envio_mensaje, cantidad, producto, carrito))
                .setPositiveButton(R.string.enviar, (d, w) -> alConfirmar.run())
                .setNegativeButton(R.string.cancelar, null)
                .show();
    }
}
