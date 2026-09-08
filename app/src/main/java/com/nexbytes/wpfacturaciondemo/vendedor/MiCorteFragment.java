package com.nexbytes.wpfacturaciondemo.vendedor;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.SessionManager;
import com.nexbytes.wpfacturaciondemo.corte.FacturaDesgloseAdapter;
import com.nexbytes.wpfacturaciondemo.util.ErroresFirestore;
import com.nexbytes.wpfacturaciondemo.util.EstadoListaHelper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

public class MiCorteFragment extends Fragment {

    private final FacturaRepository facturaRepo = new FacturaRepository();

    private TextView txtMiGanancia, txtTotalVendido, txtCantidadVentas, txtTicketPromedio;
    private FacturaDesgloseAdapter adapter;
    private EstadoListaHelper estado;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_mi_corte, container, false);

        RecyclerView recycler = view.findViewById(R.id.recycler_mis_ventas);
        recycler.setLayoutManager(new LinearLayoutManager(getContext()));
        adapter = new FacturaDesgloseAdapter(new ArrayList<>());
        recycler.setAdapter(adapter);

        estado = new EstadoListaHelper(view, recycler);
        txtMiGanancia = view.findViewById(R.id.txt_mi_ganancia);
        txtTotalVendido = view.findViewById(R.id.txt_total_vendido);
        txtCantidadVentas = view.findViewById(R.id.txt_cantidad_ventas);
        txtTicketPromedio = view.findViewById(R.id.txt_ticket_promedio);

        SwipeRefreshLayout swipe = view.findViewById(R.id.swipe_mi_corte);
        swipe.setOnRefreshListener(() -> cargar(swipe));

        cargar(null);
        return view;
    }

    private void cargar(@Nullable SwipeRefreshLayout swipe) {
        if (swipe == null) estado.mostrarCargando();

        String uid = SessionManager.getInstance().getUid();

        facturaRepo.obtenerFacturasDelDia(uid, null, new FacturaRepository.FacturasCallback() {
            @Override
            public void onExito(List<Venta> facturas) {
                if (!isAdded()) return;
                if (swipe != null) swipe.setRefreshing(false);

                pintarResumen(facturas);
                adapter.actualizar(facturas, new HashMap<>());

                if (facturas.isEmpty()) {
                    estado.mostrarVacio(R.string.sin_ventas_hoy_vendedor, R.drawable.ic_factura);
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

    private void pintarResumen(List<Venta> facturas) {
        double totalVendido = 0, miGanancia = 0;

        for (Venta v : facturas) {
            totalVendido += v.getTotalTicket();
            miGanancia += v.getGananciaVendedorTotal();
        }

        // La ganancia del vendedor va primero y en grande: es lo que vino a ver
        txtMiGanancia.setText(getString(R.string.formato_total, miGanancia));
        txtTotalVendido.setText(getString(R.string.formato_total, totalVendido));
        txtCantidadVentas.setText(getResources().getQuantityString(
                R.plurals.ventas_realizadas, facturas.size(), facturas.size()));

        double promedio = facturas.isEmpty() ? 0 : totalVendido / facturas.size();
        txtTicketPromedio.setText(getString(R.string.ticket_promedio, promedio));
    }
}
