package com.nexbytes.wpfacturaciondemo.corte;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.util.ErroresFirestore;
import com.nexbytes.wpfacturaciondemo.util.EstadoListaHelper;

import java.util.ArrayList;
import java.util.List;

public class TopGananciaExtraFragment extends Fragment {

    private static final String ARG_VENDEDOR_ID = "vendedor_id";

    private final CorteDiarioRepository repository = new CorteDiarioRepository();
    private TopGananciaAdapter adapter;
    private EstadoListaHelper estado;
    private String vendedorId;
    private String carritoFiltro = null;

    public static TopGananciaExtraFragment newInstance(@Nullable String vendedorId) {
        TopGananciaExtraFragment f = new TopGananciaExtraFragment();
        Bundle args = new Bundle();
        args.putString(ARG_VENDEDOR_ID, vendedorId);
        f.setArguments(args);
        return f;
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_top_ganancia, container, false);
        vendedorId = getArguments() != null ? getArguments().getString(ARG_VENDEDOR_ID) : null;

        RecyclerView recyclerView = view.findViewById(R.id.recycler_top_ganancia);
        recyclerView.setLayoutManager(new LinearLayoutManager(getContext()));

        adapter = new TopGananciaAdapter(new ArrayList<>());
        recyclerView.setAdapter(adapter);

        estado = new EstadoListaHelper(view, recyclerView);

        SwipeRefreshLayout swipe = view.findViewById(R.id.swipe_top);
        swipe.setOnRefreshListener(() -> cargar(swipe));

        if (getParentFragment() != null) {
            new ViewModelProvider(getParentFragment()).get(CorteViewModel.class)
                    .getCarritoFiltro().observe(getViewLifecycleOwner(), carritoId -> {
                        this.carritoFiltro = carritoId;
                        cargar(null);
                    });
        } else {
            cargar(null);
        }

        return view;
    }

    private void cargar(@Nullable SwipeRefreshLayout swipe) {
        if (swipe == null) estado.mostrarCargando();

        repository.obtenerTopGananciaExtra(vendedorId, carritoFiltro, 10, new CorteDiarioRepository.TopCallback() {
            @Override
            public void onExito(List<VentaResumen> top) {
                if (!isAdded()) return;
                if (swipe != null) swipe.setRefreshing(false);

                adapter.actualizar(top);

                if (top.isEmpty()) {
                    estado.mostrarVacio(R.string.sin_ganancia_extra_hoy, R.drawable.ic_trending_up);
                } else {
                    estado.mostrarContenido();
                }
            }

            @Override
            public void onError(Exception e) {
                if (!isAdded()) return;
                if (swipe != null) swipe.setRefreshing(false);
                estado.mostrarError(ErroresFirestore.traducir(requireContext(), e), () -> cargar(null));
            }
        });
    }
}