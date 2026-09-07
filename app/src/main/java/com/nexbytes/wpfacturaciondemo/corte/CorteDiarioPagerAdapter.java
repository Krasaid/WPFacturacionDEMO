package com.nexbytes.wpfacturaciondemo.corte;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.viewpager2.adapter.FragmentStateAdapter;

public class CorteDiarioPagerAdapter extends FragmentStateAdapter {

    private final boolean esAdmin;
    private final String carritoFiltro;
    private final String vendedorFiltro;

    public CorteDiarioPagerAdapter(Fragment fragment, boolean esAdmin,
                                    String carritoFiltro, String vendedorFiltro) {
        super(fragment);
        this.esAdmin = esAdmin;
        this.carritoFiltro = carritoFiltro;
        this.vendedorFiltro = vendedorFiltro;
    }

    @NonNull
    @Override
    public Fragment createFragment(int position) {
        if (position == 0) {
            return ResumenDiarioFragment.newInstance(esAdmin, carritoFiltro);
        } else {
            return TopGananciaExtraFragment.newInstance(vendedorFiltro);
        }
    }

    @Override
    public int getItemCount() { return 2; }
}