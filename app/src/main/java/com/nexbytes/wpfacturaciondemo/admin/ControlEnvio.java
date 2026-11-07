package com.nexbytes.wpfacturaciondemo.admin;

import android.content.Context;
import android.view.View;
import android.widget.Button;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;

import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.SessionManager;
import com.nexbytes.wpfacturaciondemo.inventario.InventarioRepository;
import com.nexbytes.wpfacturaciondemo.inventario.PreciosEnvio;

/**
 * Lleva un envío de stock desde el primer toque hasta saber si se aplicó, para que repetirlo nunca
 * sume dos veces. El id se fija antes de enviar y se reutiliza en cada reintento: la transacción
 * no hace nada si ya existe el movimiento con ese id. Si el resultado queda sin confirmar, los
 * campos se bloquean y el botón solo puede repetir ese mismo envío. Al cerrar el diálogo el id
 * queda en disco, y el siguiente diálogo pregunta al servidor antes de permitir otro envío.
 */
final class ControlEnvio {

    /** Envío con la transacción abierta. Un diálogo recreado aún no vería su movimiento en el servidor. */
    private static volatile String enCurso;

    private final DialogFragment fragmento;
    private final InventarioRepository repository;
    private final AlertDialog dialog;
    private final Button btnEnviar;
    private final Button btnCancelar;
    private final View[] campos;
    private final CharSequence textoEnviar;
    private final Context app;

    private String operacionId;
    private String sku;
    private String carritoId;
    private long cantidad;
    private Runnable alExito;
    @Nullable private PreciosEnvio.Decision decision;
    private boolean sinConfirmar;

    /** @param campos lo que define el envío: no se puede cambiar mientras esté sin confirmar. */
    ControlEnvio(DialogFragment fragmento, InventarioRepository repository, AlertDialog dialog, View... campos) {
        this.fragmento = fragmento;
        this.repository = repository;
        this.dialog = dialog;
        this.campos = campos;
        btnEnviar = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        btnCancelar = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
        textoEnviar = btnEnviar.getText();
        app = dialog.getContext().getApplicationContext();
    }

    /** Llamar al mostrar el diálogo. Enviar queda desactivado hasta saber qué pasó con el anterior. */
    void comprobarPendiente() {
        if (enCurso != null) {
            aviso(app.getString(R.string.envio_en_curso));
            dialog.dismiss();
            return;
        }
        EnvioSinConfirmar pendiente = EnvioSinConfirmar.obtener(app, SessionManager.getInstance().getUid());
        if (pendiente == null) return;

        btnEnviar.setEnabled(false);
        repository.comprobarEnvio(pendiente.carritoId, pendiente.id, new InventarioRepository.ComprobacionEnvioCallback() {
            @Override public void onAplicado() {
                EnvioSinConfirmar.limpiar(app);
                aviso(app.getString(R.string.envio_anterior_aplicado, pendiente.cantidad, pendiente.nombreProducto));
                // El stock que muestra este diálogo ya no es el real
                if (fragmento.isAdded()) dialog.dismiss();
            }
            @Override public void onNoAplicado() {
                EnvioSinConfirmar.limpiar(app);
                if (fragmento.isAdded()) btnEnviar.setEnabled(true);
            }
            @Override public void onSinRespuesta() {
                aviso(app.getString(R.string.envio_anterior_sin_respuesta));
            }
        });
    }

    /** True si había un envío sin confirmar y se repitió: el diálogo no debe leer sus campos. */
    boolean reintentar() {
        if (!sinConfirmar) return false;
        intentar(decision);
        return true;
    }

    void enviar(String sku, String nombreProducto, String carritoId, long cantidad, Runnable alExito) {
        this.sku = sku;
        this.carritoId = carritoId;
        this.cantidad = cantidad;
        this.alExito = alExito;
        operacionId = repository.nuevoIdEnvio(carritoId);
        EnvioSinConfirmar.guardar(app, SessionManager.getInstance().getUid(), operacionId, carritoId,
                nombreProducto, cantidad);
        intentar(null);
    }

    /** decision null: primer intento; si el carrito tiene otro precio, se pregunta y se reintenta. */
    private void intentar(@Nullable PreciosEnvio.Decision decision) {
        this.decision = decision;
        enCurso = operacionId;
        btnEnviar.setEnabled(false);
        btnCancelar.setEnabled(false);
        fragmento.setCancelable(false);

        repository.transferirStockACarrito(operacionId, sku, carritoId, cantidad, decision,
                new InventarioRepository.EnvioCallback() {
                    @Override public void onExito() {
                        enCurso = null;
                        EnvioSinConfirmar.limpiar(app);
                        if (fragmento.isAdded()) alExito.run();
                    }
                    @Override public void onPrecioDistinto(double precioCarrito, double precioInventario) {
                        enCurso = null;
                        if (!fragmento.isAdded()) {
                            EnvioSinConfirmar.limpiar(app);
                            return;
                        }
                        PreguntaPrecioEnvio.mostrar(fragmento.requireContext(), precioCarrito, precioInventario,
                                ControlEnvio.this::intentar, ControlEnvio.this::descartar);
                    }
                    @Override public void onError(String mensaje, boolean sinRespuesta) {
                        enCurso = null;
                        if (sinRespuesta) {
                            aviso(app.getString(R.string.envio_sin_confirmar));
                            if (fragmento.isAdded()) esperarReintento();
                        } else {
                            aviso(mensaje);
                            descartar();
                        }
                    }
                });
    }

    private void esperarReintento() {
        sinConfirmar = true;
        for (View campo : campos) campo.setEnabled(false);
        btnEnviar.setText(R.string.reintentar);
        activarBotones();
    }

    /** El envío no se aplicó: se puede corregir y enviar otro. */
    private void descartar() {
        EnvioSinConfirmar.limpiar(app);
        if (!fragmento.isAdded()) return;
        sinConfirmar = false;
        for (View campo : campos) campo.setEnabled(true);
        btnEnviar.setText(textoEnviar);
        activarBotones();
    }

    private void activarBotones() {
        btnEnviar.setEnabled(true);
        btnCancelar.setEnabled(true);
        fragmento.setCancelable(true);
    }

    private void aviso(String mensaje) {
        Toast.makeText(app, mensaje, Toast.LENGTH_LONG).show();
    }
}
