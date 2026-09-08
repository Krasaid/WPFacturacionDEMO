package com.nexbytes.wpfacturaciondemo.util;

import android.view.View;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

public class InsetsUtils {

    /**
     * Ajusta el padding inferior de la vista según el teclado y la barra de navegación.
     * Funciona en todas las versiones, incluido el edge-to-edge obligatorio de Android 15+.
     */
    public static void aplicarInsetsTeclado(View root) {
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, windowInsets) -> {
            Insets teclado = windowInsets.getInsets(WindowInsetsCompat.Type.ime());
            Insets barras = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());

            // El teclado manda cuando está visible; si no, la barra de navegación
            int abajo = Math.max(teclado.bottom, barras.bottom);

            v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), abajo);
            return windowInsets;
        });
    }

    /** Ajusta también el padding superior, para pantallas sin toolbar. */
    public static void aplicarInsetsCompletos(View root) {
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, windowInsets) -> {
            Insets teclado = windowInsets.getInsets(WindowInsetsCompat.Type.ime());
            Insets barras = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());

            v.setPadding(barras.left, barras.top, barras.right,
                    Math.max(teclado.bottom, barras.bottom));
            return windowInsets;
        });
    }
}
