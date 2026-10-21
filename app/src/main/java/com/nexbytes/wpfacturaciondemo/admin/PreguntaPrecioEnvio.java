package com.nexbytes.wpfacturaciondemo.admin;

import android.content.Context;

import androidx.appcompat.app.AlertDialog;

import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.inventario.PreciosEnvio;

/** Pregunta al admin qué precio queda en el carrito cuando el inventario tiene otro. */
final class PreguntaPrecioEnvio {

    interface AlDecidir {
        void elegir(PreciosEnvio.Decision decision);
    }

    private PreguntaPrecioEnvio() {}

    static void mostrar(Context context, double precioCarrito, double precioInventario,
                        AlDecidir alDecidir, Runnable alCancelar) {
        new AlertDialog.Builder(context)
                .setTitle(R.string.precio_distinto_titulo)
                .setMessage(context.getString(R.string.precio_distinto_mensaje, precioCarrito, precioInventario))
                .setPositiveButton(context.getString(R.string.precio_distinto_actualizar, precioInventario),
                        (d, w) -> alDecidir.elegir(PreciosEnvio.Decision.actualizarA(precioInventario)))
                .setNegativeButton(context.getString(R.string.precio_distinto_mantener, precioCarrito),
                        (d, w) -> alDecidir.elegir(PreciosEnvio.Decision.mantener()))
                .setNeutralButton(R.string.cancelar, (d, w) -> alCancelar.run())
                .setOnCancelListener(d -> alCancelar.run())
                .show();
    }
}
