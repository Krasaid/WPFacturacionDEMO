package com.nexbytes.wpfacturaciondemo.admin;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.chip.ChipGroup;
import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.corte.FacturaDesgloseAdapter;
import com.nexbytes.wpfacturaciondemo.corte.ResumenDiario;
import com.nexbytes.wpfacturaciondemo.util.ErroresFirestore;
import com.nexbytes.wpfacturaciondemo.util.EstadoListaHelper;
import com.nexbytes.wpfacturaciondemo.util.FechaUtils;
import com.nexbytes.wpfacturaciondemo.vendedor.Venta;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;

public class HistorialFragment extends Fragment {

    private enum Periodo { DIA, MES, ANIO }

    private final HistorialRepository repository = new HistorialRepository();
    private Periodo periodo = Periodo.DIA;
    private Calendar fecha = Calendar.getInstance();

    private FacturaDesgloseAdapter adapter;
    private EstadoListaHelper estado;
    private TextView txtPeriodo, txtTotal, txtCantidad, txtGanancias, txtTituloFacturas;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_historial, container, false);

        RecyclerView recycler = view.findViewById(R.id.recycler_historial);
        recycler.setLayoutManager(new LinearLayoutManager(getContext()));
        adapter = new FacturaDesgloseAdapter(new ArrayList<>());
        recycler.setAdapter(adapter);

        estado = new EstadoListaHelper(view, recycler);
        txtPeriodo = view.findViewById(R.id.txt_periodo);
        txtTotal = view.findViewById(R.id.txt_total_periodo);
        txtCantidad = view.findViewById(R.id.txt_cantidad_ventas);
        txtGanancias = view.findViewById(R.id.txt_ganancias_periodo);
        txtTituloFacturas = view.findViewById(R.id.txt_titulo_facturas);

        ChipGroup chips = view.findViewById(R.id.chip_group_periodo);
        chips.setOnCheckedStateChangeListener((group, ids) -> {
            if (ids.isEmpty()) return;
            int id = ids.get(0);
            if (id == R.id.chip_dia) periodo = Periodo.DIA;
            else if (id == R.id.chip_mes) periodo = Periodo.MES;
            else periodo = Periodo.ANIO;
            actualizarEtiqueta();
            cargar();
        });

        view.findViewById(R.id.btn_anterior).setOnClickListener(v -> mover(-1));
        view.findViewById(R.id.btn_siguiente).setOnClickListener(v -> mover(1));
        txtPeriodo.setOnClickListener(v -> abrirSelectorFecha());

        actualizarEtiqueta();
        cargar();
        return view;
    }

    private void mover(int delta) {
        switch (periodo) {
            case DIA:  fecha.add(Calendar.DAY_OF_MONTH, delta); break;
            case MES:  fecha.add(Calendar.MONTH, delta); break;
            case ANIO: fecha.add(Calendar.YEAR, delta); break;
        }
        // No permitir períodos futuros
        if (fecha.after(Calendar.getInstance())) {
            fecha = Calendar.getInstance();
            Toast.makeText(getContext(), R.string.sin_periodos_futuros, Toast.LENGTH_SHORT).show();
        }
        actualizarEtiqueta();
        cargar();
    }

    private void actualizarEtiqueta() {
        switch (periodo) {
            case MES:  txtPeriodo.setText(FechaUtils.etiquetaMes(fecha)); break;
            case ANIO: txtPeriodo.setText(String.valueOf(fecha.get(Calendar.YEAR))); break;
            default:   txtPeriodo.setText(FechaUtils.etiquetaDia(fecha));
        }
    }

    private Date[] rangoActual() {
        int a = fecha.get(Calendar.YEAR), m = fecha.get(Calendar.MONTH), d = fecha.get(Calendar.DAY_OF_MONTH);
        switch (periodo) {
            case MES:  return FechaUtils.rangoMes(a, m);
            case ANIO: return FechaUtils.rangoAnio(a);
            default:   return FechaUtils.rangoDia(a, m, d);
        }
    }

    private void cargar() {
        Date[] rango = rangoActual();
        boolean conDetalle = periodo != Periodo.ANIO;

        txtTituloFacturas.setVisibility(conDetalle ? View.VISIBLE : View.GONE);

        if (conDetalle) {
            cargarConFacturas(rango);
        } else {
            cargarSoloTotales(rango);
        }
    }

    private void cargarConFacturas(Date[] rango) {
        estado.mostrarCargando();

        repository.obtenerFacturas(rango[0], rango[1], null,
            new HistorialRepository.FacturasCallback() {
                @Override
                public void onExito(List<Venta> facturas) {
                    if (!isAdded()) return;

                    adapter.actualizar(facturas, new HashMap<>());
                    pintarTotalesDesdeLista(facturas);

                    if (facturas.isEmpty()) {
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

    private void cargarSoloTotales(Date[] rango) {
        estado.mostrarCargando();

        repository.obtenerTotales(rango[0], rango[1], null,
            new HistorialRepository.TotalesCallback() {
                @Override
                public void onExito(ResumenDiario r) {
                    if (!isAdded()) return;
                    txtTotal.setText(getString(R.string.formato_total, r.getTotalVendido()));
                    txtCantidad.setText(getResources().getQuantityString(
                            R.plurals.ventas_realizadas, r.getCantidadVentas(), r.getCantidadVentas()));
                    txtGanancias.setText(getString(R.string.ganancias_resumen,
                            r.getGananciaEmpresa(), r.getGananciaVendedor()));

                    adapter.actualizar(new ArrayList<>(), new HashMap<>());
                    estado.mostrarVacio(R.string.anio_solo_totales, R.drawable.ic_corte);
                }

                @Override
                public void onError(Exception e) {
                    if (!isAdded()) return;
                    estado.mostrarError(ErroresFirestore.traducir(requireContext(), e), () -> cargar());
                }
            });
    }

    private void pintarTotalesDesdeLista(List<Venta> facturas) {
        double total = 0, empresa = 0, vendedor = 0;
        for (Venta v : facturas) {
            total += v.getTotalTicket();
            empresa += v.getGananciaEmpresaTotal();
            vendedor += v.getGananciaVendedorTotal();
        }
        txtTotal.setText(getString(R.string.formato_total, total));
        txtCantidad.setText(getResources().getQuantityString(
                R.plurals.ventas_realizadas, facturas.size(), facturas.size()));
        txtGanancias.setText(getString(R.string.ganancias_resumen, empresa, vendedor));
    }

    private void abrirSelectorFecha() {
        DatePickerDialog dialog = new DatePickerDialog(requireContext(),
            (v, year, month, day) -> {
                fecha.set(year, month, day);
                actualizarEtiqueta();
                cargar();
            },
            fecha.get(Calendar.YEAR), fecha.get(Calendar.MONTH), fecha.get(Calendar.DAY_OF_MONTH));

        dialog.getDatePicker().setMaxDate(System.currentTimeMillis());
        dialog.show();
    }
}
