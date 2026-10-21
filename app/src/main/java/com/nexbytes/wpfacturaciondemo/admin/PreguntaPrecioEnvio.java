package com.nexbytes.wpfacturaciondemo.admin;

import android.content.Context;

import androidx.appcompat.app.AlertDialog;

import com.nexbytes.wpfacturaciondemo.R;

/** Pregunta al admin qué precio queda en el carrito cuando el inventario tiene otro. */
final class PreguntaPrecioEnvio {

    interface Decision {
        void elegir(boolean actualizarPrecio);
    }

    private PreguntaPrecioEnvio() {}

    static void mostrar(Context context, double precioCarrito, double precioInventario,
                        Decision decision, Runnable alCancelar) {
        new AlertDialog.Builder(context)
                .setTitle(R.string.precio_distinto_titulo)
                .setMessage(context.getString(R.string.precio_distinto_mensaje, precioCarrito, precioInventario))
                .setPositiveButton(context.getString(R.string.precio_distinto_actualizar, precioInventario),
                        (d, w) -> decision.elegir(true))
                .setNegativeButton(context.getString(R.string.precio_distinto_mantener, precioCarrito),
                        (d, w) -> decision.elegir(false))
                .setNeutralButton(R.string.cancelar, (d, w) -> alCancelar.run())
                .setOnCancelListener(d -> alCancelar.run())
                .show();
    }
}
