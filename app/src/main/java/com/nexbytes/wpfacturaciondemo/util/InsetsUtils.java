package com.nexbytes.wpfacturaciondemo.util;

import android.view.View;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

public class InsetsUtils {

    /**
     * Aplica los márgenes del sistema (barra de estado, navegación y teclado)
     * como padding de la vista raíz. Funciona igual en todas las versiones.
     */
    public static void aplicarInsets(View root) {
        if (root == null) return;
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets barras = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            Insets teclado = insets.getInsets(WindowInsetsCompat.Type.ime());

            v.setPadding(
                    barras.left,
                    barras.top,
                    barras.right,
                    Math.max(barras.bottom, teclado.bottom));

            return WindowInsetsCompat.CONSUMED;
        });
    }

    /**
     * Para pantallas con toolbar de color: la toolbar se pinta bajo la barra de
     * estado, y solo se aplica padding superior a ella.
     */
    public static void aplicarInsetsConToolbar(View root, View toolbar) {
        if (root == null) return;
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets barras = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            Insets teclado = insets.getInsets(WindowInsetsCompat.Type.ime());

            if (toolbar != null) {
                // La toolbar absorbe la barra de estado
                toolbar.setPadding(0, barras.top, 0, 0);
            }

            v.setPadding(
                    barras.left,
                    0,
                    barras.right,
                    Math.max(barras.bottom, teclado.bottom));

            return WindowInsetsCompat.CONSUMED;
        });
    }
}
