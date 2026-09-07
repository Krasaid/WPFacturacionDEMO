package com.nexbytes.wpfacturaciondemo.util;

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
    }

    public void mostrarCargando() {
        progress.setVisibility(View.VISIBLE);
        contenedorMensaje.setVisibility(View.GONE);
        if (recyclerView != null) recyclerView.setVisibility(View.GONE);
    }

    public void mostrarContenido() {
        progress.setVisibility(View.GONE);
        contenedorMensaje.setVisibility(View.GONE);
        if (recyclerView != null) recyclerView.setVisibility(View.VISIBLE);
    }

    public void mostrarVacio(@StringRes int mensaje, @DrawableRes int icono) {
        progress.setVisibility(View.GONE);
        if (recyclerView != null) recyclerView.setVisibility(View.GONE);
        contenedorMensaje.setVisibility(View.VISIBLE);
        imgEstado.setImageResource(icono);
        txtMensaje.setText(mensaje);
        btnReintentar.setVisibility(View.GONE);
    }

    public void mostrarError(String mensaje, Runnable alReintentar) {
        progress.setVisibility(View.GONE);
        if (recyclerView != null) recyclerView.setVisibility(View.GONE);
        contenedorMensaje.setVisibility(View.VISIBLE);
        imgEstado.setImageResource(R.drawable.ic_error_outline); // Usar icono propio más adelante
        txtMensaje.setText(mensaje);
        btnReintentar.setVisibility(View.VISIBLE);
        btnReintentar.setOnClickListener(v -> alReintentar.run());
    }
}