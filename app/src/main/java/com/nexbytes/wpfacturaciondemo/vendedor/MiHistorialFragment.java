package com.nexbytes.wpfacturaciondemo.vendedor;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.util.Log;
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
import com.nexbytes.wpfacturaciondemo.util.Config;
import com.nexbytes.wpfacturaciondemo.util.ErroresFirestore;
import com.nexbytes.wpfacturaciondemo.util.EstadoListaHelper;
import com.nexbytes.wpfacturaciondemo.util.FechaUtils;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class MiHistorialFragment extends Fragment
        implements FacturaDesgloseAdapter.OnFacturaClickListener {

    private enum Periodo { DIA, MES }

    private final HistorialVendedorRepository repository = new HistorialVendedorRepository();
    private Periodo periodo = Periodo.DIA;
    private Calendar fecha = Calendar.getInstance();

    private FacturaDesgloseAdapter adapter;
    private EstadoListaHelper estado;
    private TextView txtPeriodo, txtGanancia, txtResumen;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_mi_historial, container, false);

        RecyclerView recycler = view.findViewById(R.id.recycler_mi_historial);
        recycler.setLayoutManager(new LinearLayoutManager(getContext()));
        adapter = new FacturaDesgloseAdapter(new ArrayList<>(), this);
        recycler.setAdapter(adapter);

        estado = new EstadoListaHelper(view, recycler);
        txtPeriodo = view.findViewById(R.id.txt_periodo_vend);
        txtGanancia = view.findViewById(R.id.txt_mi_ganancia_periodo);
        txtResumen = view.findViewById(R.id.txt_resumen_ventas_vend);

        ChipGroup chips = view.findViewById(R.id.chip_group_periodo_vend);
        chips.setOnCheckedStateChangeListener((group, ids) -> {
            if (ids.isEmpty()) return;
            periodo = ids.get(0) == R.id.chip_dia_vend ? Periodo.DIA : Periodo.MES;
            actualizarEtiqueta();
            cargar();
        });

        view.findViewById(R.id.btn_anterior_vend).setOnClickListener(v -> mover(-1));
        view.findViewById(R.id.btn_siguiente_vend).setOnClickListener(v -> mover(1));
        txtPeriodo.setOnClickListener(v -> abrirSelectorFecha());

        actualizarEtiqueta();
        cargar();
        return view;
    }

    private void cargar() {
        estado.mostrarCargando();

        int a = fecha.get(Calendar.YEAR), m = fecha.get(Calendar.MONTH), d = fecha.get(Calendar.DAY_OF_MONTH);
        Date[] rango = periodo == Periodo.MES
                ? FechaUtils.rangoMes(a, m)
                : FechaUtils.rangoDia(a, m, d);

        String[] rangoTexto = periodo == Periodo.MES
                ? FechaUtils.rangoTextoMes(a, m)
                : FechaUtils.rangoTextoDia(a, m, d);

        repository.obtenerMisVentas(rango[0], rango[1],
                new HistorialVendedorRepository.FacturasCallback() {
                    @Override
                    public void onExito(List<Venta> facturas) {
                        if (!isAdded()) return;

                        pintarResumen(facturas);

                        if (facturas.isEmpty()) {
                            adapter.actualizar(new ArrayList<>(), new HashMap<>());
                            estado.mostrarVacio(R.string.sin_ventas_periodo_vend, R.drawable.ic_factura);
                            return;
                        }

                        // Segunda consulta: los items de todas las facturas del vendedor
                        repository.obtenerItemsAgrupados(rangoTexto[0], rangoTexto[1],
                                new HistorialVendedorRepository.ItemsPorTicketCallback() {
                                    @Override
                                    public void onExito(Map<String, List<Venta.ItemVenta>> mapa) {
                                        if (!isAdded()) return;
                                        if (Config.DEBUG) Log.e("WP_ITEMS", "Tickets con items: " + mapa.size());
                                        adapter.actualizar(facturas, mapa);
                                        estado.mostrarContenido();
                                    }

                                    @Override
                                    public void onError(Exception e) {
                                        if (Config.DEBUG) Log.e("WP_ITEMS", "Error cargando items", e);
                                        if (!isAdded()) return;
                                        adapter.actualizar(facturas, new HashMap<>());
                                        estado.mostrarContenido();
                                    }
                                });
                    }

                    @Override
                    public void onError(Exception e) {
                        if (!isAdded()) return;
                        estado.mostrarError(ErroresFirestore.traducir(requireContext(), e), () -> cargar());
                    }
                });
    }

    private void pintarResumen(List<Venta> facturas) {
        double ganancia = 0, totalVendido = 0;
        int ventasValidas = 0;
        for (Venta v : facturas) {
            if (v.isAnulada()) continue;
            ganancia += v.getGananciaVendedorTotal();
            totalVendido += v.getTotalTicket();
            ventasValidas++;
        }

        txtGanancia.setText(getString(R.string.formato_total, ganancia));
        txtResumen.setText(getString(R.string.resumen_ventas_vendedor,
                ventasValidas, totalVendido));
    }

    @Override
    public void onVerDetalle(Venta venta) {
        DetalleFacturaDialogFragment dialog =
                DetalleFacturaDialogFragment.newInstance(venta.getId(), false);
        dialog.show(getChildFragmentManager(), "detalle_factura");

        // Al cerrarse, recarga por si hubo anulación
        getChildFragmentManager().setFragmentResultListener("venta_anulada", this,
                (key, bundle) -> cargar());
    }

    private void mover(int delta) {
        if (periodo == Periodo.DIA) {
            fecha.add(Calendar.DAY_OF_MONTH, delta);
        } else {
            fecha.add(Calendar.MONTH, delta);
        }
        if (fecha.after(Calendar.getInstance())) {
            fecha = Calendar.getInstance();
            Toast.makeText(getContext(), R.string.sin_periodos_futuros, Toast.LENGTH_SHORT).show();
        }
        actualizarEtiqueta();
        cargar();
    }

    private void actualizarEtiqueta() {
        txtPeriodo.setText(periodo == Periodo.MES
                ? FechaUtils.etiquetaMes(fecha)
                : FechaUtils.etiquetaDia(fecha));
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