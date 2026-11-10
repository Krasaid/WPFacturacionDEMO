package com.nexbytes.wpfacturaciondemo.admin;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;

import com.google.android.material.tabs.TabLayout;
import com.nexbytes.wpfacturaciondemo.R;

/**
 * Bitácora de stock (solo ADMIN), en dos pestañas: "Cuadre" (cuadre de inventario, la vista inicial)
 * y "Movimientos" (la bitácora detallada con Verificar). Cada pestaña conserva su estado al cambiar.
 */
public class PanelBitacoraFragment extends Fragment {

    public static final int CUADRE = 0;
    public static final int MOVIMIENTOS = 1;

    private static final String ARG_PESTANA = "pestana";
    private static final String ARG_PRODUCTO = "producto_id";
    private static final String ARG_CARRITO = "carrito_id";
    private static final String TAG_CUADRE = "cuadre";
    private static final String TAG_MOVIMIENTOS = "movimientos";

    /** Con producto o carrito, la pestaña Movimientos abre filtrada. */
    public static PanelBitacoraFragment newInstance(int pestana, @Nullable String productoId, @Nullable String carritoId) {
        PanelBitacoraFragment f = new PanelBitacoraFragment();
        Bundle args = new Bundle();
        args.putInt(ARG_PESTANA, pestana);
        args.putString(ARG_PRODUCTO, productoId);
        args.putString(ARG_CARRITO, carritoId);
        f.setArguments(args);
        return f;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_panel_bitacora, container, false);
        TabLayout tabs = view.findViewById(R.id.tabs_panel_bitacora);
        tabs.addTab(tabs.newTab().setText(R.string.cuadre_pestana));
        tabs.addTab(tabs.newTab().setText(R.string.movimientos_pestana));
        int inicial = getArguments() != null ? getArguments().getInt(ARG_PESTANA, CUADRE) : CUADRE;
        if (savedInstanceState == null) mostrar(inicial);
        TabLayout.Tab elegida = tabs.getTabAt(inicial);
        if (elegida != null) elegida.select();
        tabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override public void onTabSelected(TabLayout.Tab tab) { mostrar(tab.getPosition()); }
            @Override public void onTabUnselected(TabLayout.Tab tab) {}
            @Override public void onTabReselected(TabLayout.Tab tab) {}
        });
        return view;
    }

    private void mostrar(int pestana) {
        FragmentManager fm = getChildFragmentManager();
        Fragment cuadre = fm.findFragmentByTag(TAG_CUADRE);
        Fragment movimientos = fm.findFragmentByTag(TAG_MOVIMIENTOS);
        FragmentTransaction t = fm.beginTransaction();
        if (pestana == CUADRE) {
            if (cuadre == null) t.add(R.id.contenedor_panel_bitacora, new CuadreFragment(), TAG_CUADRE);
            else t.show(cuadre);
            if (movimientos != null) t.hide(movimientos);
        } else {
            if (movimientos == null) {
                String producto = getArguments() != null ? getArguments().getString(ARG_PRODUCTO) : null;
                String carrito = getArguments() != null ? getArguments().getString(ARG_CARRITO) : null;
                t.add(R.id.contenedor_panel_bitacora, BitacoraFragment.newInstance(producto, carrito), TAG_MOVIMIENTOS);
            } else {
                t.show(movimientos);
            }
            if (cuadre != null) t.hide(cuadre);
        }
        t.commitNow();
    }
}
