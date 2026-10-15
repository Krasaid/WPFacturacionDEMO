package com.nexbytes.wpfacturaciondemo.corte;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.util.ErroresFirestore;
import com.nexbytes.wpfacturaciondemo.util.EstadoListaHelper;
import com.nexbytes.wpfacturaciondemo.util.FechaUtils;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class VentasPorVendedorFragment extends Fragment {

    private enum Periodo { DIA, MES }

    private final HistorialVendedorRepository repository = new HistorialVendedorRepository();
    private Periodo periodo = Periodo.DIA;
    private final Calendar fecha = Calendar.getInstance();

    private ResumenVendedorAdapter adapter;
    private EstadoListaHelper estado;
    private TextView txtPeriodo, txtTotalGeneral, txtDesgloseGeneral;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_ventas_por_vendedor, container, false);

        txtPeriodo = view.findViewById(R.id.txt_periodo);
        txtTotalGeneral = view.findViewById(R.id.txt_total_general);
        txtDesgloseGeneral = view.findViewById(R.id.txt_desglose_general);

        RecyclerView recyclerView = view.findViewById(R.id.recycler_vendedores);
        recyclerView.setLayoutManager(new LinearLayoutManager(getContext()));
        adapter = new ResumenVendedorAdapter(new ArrayList<>());
        recyclerView.setAdapter(adapter);

        estado = new EstadoListaHelper(view, recyclerView);

        ChipGroup chipGroupPeriodo = view.findViewById(R.id.chip_group_periodo);
        Chip chipMes = view.findViewById(R.id.chip_mes);

        chipGroupPeriodo.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.contains(chipMes.getId())) {
                periodo = Periodo.MES;
            } else {
                periodo = Periodo.DIA;
            }
            cargar();
        });

        ImageButton btnAnterior = view.findViewById(R.id.btn_fecha_anterior);
        ImageButton btnSiguiente = view.findViewById(R.id.btn_fecha_siguiente);

        btnAnterior.setOnClickListener(v -> {
            if (periodo == Periodo.MES) {
                fecha.add(Calendar.MONTH, -1);
            } else {
                fecha.add(Calendar.DAY_OF_MONTH, -1);
            }
            cargar();
        });

        btnSiguiente.setOnClickListener(v -> {
            if (periodo == Periodo.MES) {
                fecha.add(Calendar.MONTH, 1);
            } else {
                fecha.add(Calendar.DAY_OF_MONTH, 1);
            }
            cargar();
        });

        cargar();
        return view;
    }

    private void cargar() {
        estado.mostrarCargando();
        actualizarTextoPeriodo();

        int a = fecha.get(Calendar.YEAR);
        int m = fecha.get(Calendar.MONTH);
        int d = fecha.get(Calendar.DAY_OF_MONTH);

        Date[] rango = periodo == Periodo.MES
                ? FechaUtils.rangoMes(a, m)
                : FechaUtils.rangoDia(a, m, d);

        repository.obtenerPorVendedor(rango[0], rango[1],
                new HistorialVendedorRepository.ResumenCallback() {
                    @Override
                    public void onExito(List<ResumenVendedor> vendedores, double totalGeneral) {
                        if (!isAdded()) return;

                        adapter.actualizar(vendedores);
                        pintarTotalGeneral(vendedores, totalGeneral);

                        if (vendedores.isEmpty()) {
                            estado.mostrarVacio(R.string.sin_ventas_periodo, R.drawable.ic_factura);
                        } else {
                            estado.mostrarContenido();
                        }
                    }

                    @Override
                    public void onError(Exception e) {
                        if (!isAdded()) return;
                        estado.mostrarError(ErroresFirestore.traducir(requireContext(), e), () -> cargar());
                    }
                });
    }

    private void actualizarTextoPeriodo() {
        Locale es = Locale.forLanguageTag("es-SV");
        if (periodo == Periodo.MES) {
            SimpleDateFormat sdf = new SimpleDateFormat("MMMM yyyy", es);
            txtPeriodo.setText(capitalizar(sdf.format(fecha.getTime())));
        } else {
            SimpleDateFormat sdf = new SimpleDateFormat("dd 'de' MMMM, yyyy", es);
            txtPeriodo.setText(sdf.format(fecha.getTime()));
        }
    }

    private String capitalizar(String texto) {
        if (texto == null || texto.isEmpty()) return "";
        return texto.substring(0, 1).toUpperCase(Locale.getDefault()) + texto.substring(1);
    }

    private void pintarTotalGeneral(List<ResumenVendedor> vendedores, double totalGeneral) {
        double empresa = 0, comisiones = 0;
        for (ResumenVendedor rv : vendedores) {
            empresa += rv.getGananciaEmpresa();
            comisiones += rv.getGananciaVendedor();
        }

        txtTotalGeneral.setText(getString(R.string.formato_total, totalGeneral));
        txtDesgloseGeneral.setText(getString(R.string.desglose_general, empresa, comisiones));
    }
}