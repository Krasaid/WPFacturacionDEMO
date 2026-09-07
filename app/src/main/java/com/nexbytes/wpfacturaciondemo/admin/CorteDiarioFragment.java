package com.nexbytes.wpfacturaciondemo.admin;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.tabs.TabLayout;
import com.google.android.material.tabs.TabLayoutMediator;
import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.SessionManager;
import com.nexbytes.wpfacturaciondemo.corte.CorteDiarioPagerAdapter;

public class CorteDiarioFragment extends Fragment {

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_corte_diario, container, false);

        TabLayout tabLayout = view.findViewById(R.id.tab_layout_corte);
        ViewPager2 viewPager = view.findViewById(R.id.view_pager_corte);

        SessionManager session = SessionManager.getInstance();
        boolean esAdmin = "ADMIN".equals(session.getRol());

        // Admin ve todo (carritoId/vendedorId = null); Vendedor queda acotado a lo suyo.
        String carritoFiltro = esAdmin ? null : session.getCarritoActivoId();
        String vendedorFiltro = esAdmin ? null : session.getUid();

        CorteDiarioPagerAdapter pagerAdapter = new CorteDiarioPagerAdapter(
                this, esAdmin, carritoFiltro, vendedorFiltro);
        viewPager.setAdapter(pagerAdapter);

        new TabLayoutMediator(tabLayout, viewPager, (tab, position) -> {
            tab.setText(position == 0
                    ? getString(R.string.tab_resumen)
                    : getString(R.string.tab_top_ganancia));
        }).attach();

        return view;
    }
}