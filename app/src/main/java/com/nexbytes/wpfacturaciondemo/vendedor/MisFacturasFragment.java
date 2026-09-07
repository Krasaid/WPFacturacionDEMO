package com.nexbytes.wpfacturaciondemo.vendedor;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.SessionManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MisFacturasFragment extends Fragment {

    private final FacturaRepository repository = new FacturaRepository();
    private FacturaAdapter adapter;
    private List<Venta> facturasCompletas = new ArrayList<>();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_mis_facturas, container, false);

        RecyclerView recyclerView = view.findViewById(R.id.recycler_facturas);
        TextView txtVacio = view.findViewById(R.id.txt_sin_facturas);
        EditText editBuscar = view.findViewById(R.id.edit_buscar_factura);

        adapter = new FacturaAdapter(new ArrayList<>(), this::abrirDetalle);
        recyclerView.setLayoutManager(new LinearLayoutManager(getContext()));
        recyclerView.setAdapter(adapter);

        editBuscar.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                filtrar(s.toString(), txtVacio);
            }
        });

        cargarFacturas(txtVacio);
        return view;
    }

    private void cargarFacturas(TextView txtVacio) {
        String vendedorId = SessionManager.getInstance().getUid(); // el empleado solo ve las suyas
        repository.obtenerFacturasDelDia(vendedorId, new FacturaRepository.FacturasCallback() {
            @Override
            public void onExito(List<Venta> facturas) {
                if (!isAdded()) return;
                facturasCompletas = facturas;
                adapter.actualizar(facturas);
                txtVacio.setVisibility(facturas.isEmpty() ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onError(Exception e) {
                if (isAdded()) {
                    Toast.makeText(getContext(), R.string.error_cargar_facturas, Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    private void filtrar(String texto, TextView txtVacio) {
        Locale locale = new Locale("es", "SV");
        String query = texto.trim().toLowerCase(locale);
        List<Venta> filtradas;

        if (query.isEmpty()) {
            filtradas = facturasCompletas;
        } else {
            filtradas = new ArrayList<>();
            for (Venta v : facturasCompletas) {
                if (v.getNombreProducto() != null && v.getNombreProducto().toLowerCase(locale).contains(query)) {
                    filtradas.add(v);
                }
            }
        }

        adapter.actualizar(filtradas);
        txtVacio.setVisibility(filtradas.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void abrirDetalle(Venta venta) {
        DetalleFacturaDialogFragment.newInstance(venta.getId(), false)
                .show(getChildFragmentManager(), "detalle_factura");
    }
}