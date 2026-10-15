package com.nexbytes.wpfacturaciondemo.util;

import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.StringRes;
import androidx.recyclerview.widget.RecyclerView;

import com.nexbytes.wpfacturaciondemo.R;

public class EstadoListaHelper {

    private final View progress;
    private final View contenedorMensaje;
    private final ImageView imgEstado;
    private final TextView txtMensaje;
    private final Button btnReintentar;
    private final RecyclerView recyclerView;

    public EstadoListaHelper(View root, RecyclerView recyclerView) {
        this.progress = root.findViewById(R.id.progress_estado);
        this.contenedorMensaje = root.findViewById(R.id.contenedor_mensaje_estado);
        this.imgEstado = root.findViewById(R.id.img_estado);
        this.txtMensaje = root.findViewById(R.id.txt_mensaje_estado);
        this.btnReintentar = root.findViewById(R.id.btn_reintentar_estado);
        this.recyclerView = recyclerView;

        if (progress == null || contenedorMensaje == null) {
            if (Config.DEBUG) Log.w("WP_ESTADO", "Falta <include layout=\"@layout/view_estado_lista\" /> en este layout");
        }
    }

    private void ver(View v, int visibilidad) {
        if (v != null) v.setVisibility(visibilidad);
    }

    public void mostrarCargando() {
        ver(progress, View.VISIBLE);
        ver(contenedorMensaje, View.GONE);
        ver(recyclerView, View.GONE);
    }

    public void mostrarContenido() {
        ver(progress, View.GONE);
        ver(contenedorMensaje, View.GONE);
        ver(recyclerView, View.VISIBLE);
    }

    public void mostrarVacio(@StringRes int mensaje, @DrawableRes int icono) {
        ver(progress, View.GONE);
        ver(recyclerView, View.GONE);
        ver(contenedorMensaje, View.VISIBLE);
        if (imgEstado != null) imgEstado.setImageResource(icono);
        if (txtMensaje != null) txtMensaje.setText(mensaje);
        ver(btnReintentar, View.GONE);
    }

    public void mostrarError(String mensaje, Runnable alReintentar) {
        ver(progress, View.GONE);
        ver(recyclerView, View.GONE);
        ver(contenedorMensaje, View.VISIBLE);
        if (imgEstado != null) imgEstado.setImageResource(R.drawable.ic_error_outline);
        if (txtMensaje != null) txtMensaje.setText(mensaje);
        ver(btnReintentar, View.VISIBLE);
        if (btnReintentar != null) btnReintentar.setOnClickListener(v -> alReintentar.run());
    }
}