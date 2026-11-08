package com.nexbytes.wpfacturaciondemo.admin;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.inventario.InventarioRepository;
import com.nexbytes.wpfacturaciondemo.inventario.ProductoInventario;
import com.nexbytes.wpfacturaciondemo.util.CodigoProducto;

/** Pide una cantidad y la suma a la bodega de un producto: lo usan el inventario y el alta de productos. */
final class DialogoStockBodega {

    interface AlTerminar {
        void agregado(long cantidad);
    }

    /** Escritura que se hace con la cantidad elegida. */
    interface Accion {
        void ejecutar(long cantidad, InventarioRepository.SimpleCallback callback);
    }

    private DialogoStockBodega() {}

    /** "Agregar stock a bodega" de un producto activo. */
    static void mostrar(Context context, ProductoInventario producto, long cantidadSugerida,
                        @Nullable AlTerminar alAgregar, @Nullable Runnable alCancelar) {
        mostrar(context, context.getString(R.string.agregar_stock_a,
                CodigoProducto.plano(context, producto.getNombre(), producto.getSku())), cantidadSugerida,
                (cantidad, cb) -> new InventarioRepository().agregarStockAlmacen(producto.getSku(), cantidad, cb),
                alAgregar, alCancelar);
    }

    /**
     * @param cantidadSugerida se escribe en el campo si es mayor que 0
     * @param alAgregar se llama cuando la escritura terminó bien; null si no hace falta
     * @param alCancelar se llama si el admin cierra sin agregar o la escritura falla; null si no hace falta
     */
    static void mostrar(Context context, String titulo, long cantidadSugerida, Accion accion,
                        @Nullable AlTerminar alAgregar, @Nullable Runnable alCancelar) {
        View dialogView = LayoutInflater.from(context).inflate(R.layout.dialog_restock, null);
        EditText editCantidad = dialogView.findViewById(R.id.edit_cantidad_restock);
        if (cantidadSugerida > 0) editCantidad.setText(String.valueOf(cantidadSugerida));

        new AlertDialog.Builder(context)
                .setTitle(titulo)
                .setView(dialogView)
                .setPositiveButton(R.string.agregar, (dialog, which) -> {
                    long cantidad = parseLongSeguro(editCantidad.getText().toString());
                    if (cantidad <= 0) {
                        if (alCancelar != null) alCancelar.run();
                        return;
                    }
                    accion.ejecutar(cantidad, new InventarioRepository.SimpleCallback() {
                        @Override public void onExito() {
                            if (alAgregar != null) alAgregar.agregado(cantidad);
                        }
                        @Override public void onError(String mensaje) {
                            Toast.makeText(context, mensaje, Toast.LENGTH_LONG).show();
                            if (alCancelar != null) alCancelar.run();
                        }
                    });
                })
                .setNegativeButton(R.string.cancelar, (dialog, which) -> {
                    if (alCancelar != null) alCancelar.run();
                })
                .setOnCancelListener(dialog -> {
                    if (alCancelar != null) alCancelar.run();
                })
                .show();
    }

    private static long parseLongSeguro(String texto) {
        try { return Long.parseLong(texto.trim()); } catch (NumberFormatException e) { return 0; }
    }
}
