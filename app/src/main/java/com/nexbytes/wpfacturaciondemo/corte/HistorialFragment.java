package com.nexbytes.wpfacturaciondemo.corte;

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
import com.nexbytes.wpfacturaciondemo.util.Config;
import com.nexbytes.wpfacturaciondemo.util.ErroresFirestore;
import com.nexbytes.wpfacturaciondemo.util.EstadoListaHelper;
import com.nexbytes.wpfacturaciondemo.util.FechaUtils;
import com.nexbytes.wpfacturaciondemo.vendedor.DetalleFacturaDialogFragment;
import com.nexbytes.wpfacturaciondemo.vendedor.Venta;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class HistorialFragment extends Fragment
        implements FacturaDesgloseAdapter.OnFacturaClickListener {

    private enum Periodo { DIA, MES, ANIO }

    private final HistorialRepository repository = new HistorialRepository();
    private Periodo periodo = Periodo.DIA;
    private Calendar fecha = Calendar.getInstance();

    private FacturaDesgloseAdapter adapter;
    private EstadoListaHelper estado;
    private TextView txtPeriodo, txtTotal, txtCantidad, txtEmpresa, txtVendedor, txtTituloFacturas;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_historial, container, false);

        RecyclerView recycler = view.findViewById(R.id.recycler_historial);
        recycler.setLayoutManager(new LinearLayoutManager(getContext()));
        adapter = new FacturaDesgloseAdapter(new ArrayList<>(), this);
        recycler.setAdapter(adapter);

        estado = new EstadoListaHelper(view, recycler);
        txtPeriodo = view.findViewById(R.id.txt_periodo);
        txtTotal = view.findViewById(R.id.txt_total_periodo);
        txtCantidad = view.findViewById(R.id.txt_cantidad_ventas);
        txtEmpresa = view.findViewById(R.id.txt_ganancia_empresa);
        txtVendedor = view.findViewById(R.id.txt_ganancia_vendedor);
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
        estado.mostrarCargando();

        // Rango en texto para la consulta de items
        int a = fecha.get(Calendar.YEAR), m = fecha.get(Calendar.MONTH), d = fecha.get(Calendar.DAY_OF_MONTH);
        String[] rangoTexto = periodo == Periodo.MES
                ? FechaUtils.rangoTextoMes(a, m)
                : FechaUtils.rangoTextoDia(a, m, d);

        if (conDetalle) {
            repository.obtenerFacturas(rango[0], rango[1], null,
                    new HistorialRepository.FacturasCallback() {
                        @Override
                        public void onExito(List<Venta> facturas) {
                            if (!isAdded()) return;

                            pintarTotalesDesdeLista(facturas);

                            if (facturas.isEmpty()) {
                                adapter.actualizar(new ArrayList<>(), new HashMap<>());
                                estado.mostrarVacio(R.string.sin_ventas_periodo, R.drawable.ic_factura);
                                return;
                            }

                            // Segunda consulta: los items de todas las facturas
                            repository.obtenerItemsAgrupados(rangoTexto[0], rangoTexto[1],
                                    new HistorialRepository.ItemsPorTicketCallback() {
                                        @Override
                                        public void onExito(Map<String, List<Venta.ItemVenta>> mapa) {
                                            if (!isAdded()) return;
                                            if (Config.DEBUG) Log.e("WP_ITEMS", "Tickets con items (Admin): " + mapa.size());
                                            adapter.actualizar(facturas, mapa);
                                            estado.mostrarContenido();
                                        }

                                        @Override
                                        public void onError(Exception e) {
                                            if (Config.DEBUG) Log.e("WP_ITEMS", "Error cargando items (Admin)", e);
                                            if (!isAdded()) return;
                                            // Sin items, mostramos las facturas igual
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
        } else {
            repository.obtenerTotales(rango[0], rango[1], null,
                    new HistorialRepository.TotalesCallback() {
                        @Override
                        public void onExito(ResumenDiario r) {
                            if (!isAdded()) return;

                            txtTotal.setText(getString(R.string.formato_total, r.getTotalVendido()));
                            txtCantidad.setText(getResources().getQuantityString(
                                    R.plurals.ventas_realizadas, r.getCantidadVentas(), r.getCantidadVentas()));
                            txtEmpresa.setText(getString(R.string.formato_total, r.getGananciaEmpresa()));
                            txtVendedor.setText(getString(R.string.formato_total, r.getGananciaVendedor()));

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
    }

    private void pintarTotalesDesdeLista(List<Venta> facturas) {
        double total = 0, empresa = 0, vendedor = 0;
        int ventasValidas = 0;
        for (Venta v : facturas) {
            if (v.isAnulada()) continue;
            total += v.getTotalTicket();
            empresa += v.getGananciaEmpresaTotal();
            vendedor += v.getGananciaVendedorTotal();
            ventasValidas++;
        }
        txtTotal.setText(getString(R.string.formato_total, total));
        txtCantidad.setText(getResources().getQuantityString(
                R.plurals.ventas_realizadas, ventasValidas, ventasValidas));
        txtEmpresa.setText(getString(R.string.formato_total, empresa));
        txtVendedor.setText(getString(R.string.formato_total, vendedor));
    }

    @Override
    public void onVerDetalle(Venta venta) {
        DetalleFacturaDialogFragment.newInstance(venta.getId(), false)
                .show(getChildFragmentManager(), "detalle_factura");
    }

    private void mover(int delta) {
        switch (periodo) {
            case DIA:  fecha.add(Calendar.DAY_OF_MONTH, delta); break;
            case MES:  fecha.add(Calendar.MONTH, delta); break;
            case ANIO: fecha.add(Calendar.YEAR, delta); break;
        }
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