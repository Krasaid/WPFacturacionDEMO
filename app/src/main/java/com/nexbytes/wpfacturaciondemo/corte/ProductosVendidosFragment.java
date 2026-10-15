package com.nexbytes.wpfacturaciondemo.corte;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.chip.ChipGroup;
import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.util.ErroresFirestore;
import com.nexbytes.wpfacturaciondemo.util.EstadoListaHelper;
import com.nexbytes.wpfacturaciondemo.util.FechaUtils;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

public class ProductosVendidosFragment extends Fragment {

    private enum Periodo { DIA, MES, ANIO }

    private final ProductosVendidosRepository repository = new ProductosVendidosRepository();
    private Periodo periodo = Periodo.DIA;
    private Calendar fecha = Calendar.getInstance();
    private OrdenReporte orden = OrdenReporte.UNIDADES;

    private ProductoVendidoAdapter adapter;
    private EstadoListaHelper estado;
    private TextView txtPeriodo, txtResumen, txtAviso;
    private List<ProductoVendido> reporteCompleto = new ArrayList<>();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_productos_vendidos, container, false);

        RecyclerView recycler = view.findViewById(R.id.recycler_productos_vendidos);
        recycler.setLayoutManager(new LinearLayoutManager(getContext()));
        adapter = new ProductoVendidoAdapter(new ArrayList<>());
        recycler.setAdapter(adapter);

        estado = new EstadoListaHelper(view, recycler);
        txtPeriodo = view.findViewById(R.id.txt_periodo_rep);
        txtResumen = view.findViewById(R.id.txt_resumen_reporte);
        txtAviso = view.findViewById(R.id.txt_aviso_parcial);

        ChipGroup chips = view.findViewById(R.id.chip_group_periodo_rep);
        chips.setOnCheckedStateChangeListener((group, ids) -> {
            if (ids.isEmpty()) return;
            int id = ids.get(0);
            if (id == R.id.chip_dia_rep) periodo = Periodo.DIA;
            else if (id == R.id.chip_mes_rep) periodo = Periodo.MES;
            else periodo = Periodo.ANIO;
            actualizarEtiqueta();
            cargar();
        });

        Spinner spinnerOrden = view.findViewById(R.id.spinner_orden);
        String[] opciones = new String[OrdenReporte.values().length];
        for (int i = 0; i < opciones.length; i++) {
            opciones[i] = OrdenReporte.values()[i].etiqueta;
        }
        spinnerOrden.setAdapter(new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_spinner_dropdown_item, opciones));
        spinnerOrden.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                orden = OrdenReporte.values()[pos];
                aplicarOrden();
            }
            @Override public void onNothingSelected(AdapterView<?> p) {}
        });

        view.findViewById(R.id.btn_anterior_rep).setOnClickListener(v -> mover(-1));
        view.findViewById(R.id.btn_siguiente_rep).setOnClickListener(v -> mover(1));
        txtPeriodo.setOnClickListener(v -> abrirSelectorFecha());

        actualizarEtiqueta();
        cargar();
        return view;
    }

    private String[] rangoActual() {
        int a = fecha.get(Calendar.YEAR), m = fecha.get(Calendar.MONTH), d = fecha.get(Calendar.DAY_OF_MONTH);
        switch (periodo) {
            case MES:  return FechaUtils.rangoTextoMes(a, m);
            case ANIO: return FechaUtils.rangoTextoAnio(a);
            default:   return FechaUtils.rangoTextoDia(a, m, d);
        }
    }

    private void cargar() {
        estado.mostrarCargando();
        String[] rango = rangoActual();

        repository.obtenerReporte(rango[0], rango[1], null,
                new ProductosVendidosRepository.ReporteCallback() {
                    @Override
                    public void onExito(List<ProductoVendido> productos, int totalItems) {
                        if (!isAdded()) return;

                        reporteCompleto = productos;
                        aplicarOrden();

                        if (productos.isEmpty()) {
                            estado.mostrarVacio(R.string.sin_ventas_periodo, R.drawable.ic_inventario);
                            txtResumen.setText("");
                            txtAviso.setVisibility(View.GONE);
                        } else {
                            estado.mostrarContenido();
                            mostrarResumen(productos, totalItems);
                        }
                    }

                    @Override
                    public void onError(Exception e) {
                        if (!isAdded()) return;
                        estado.mostrarError(ErroresFirestore.traducir(requireContext(), e), () -> cargar());
                    }
                });
    }

    private void aplicarOrden() {
        List<ProductoVendido> copia = new ArrayList<>(reporteCompleto);
        switch (orden) {
            case RECAUDADO:
                copia.sort((a, b) -> Double.compare(b.getTotalRecaudado(), a.getTotalRecaudado()));
                break;
            case GANANCIA:
                copia.sort((a, b) -> Double.compare(b.getGananciaEmpresa(), a.getGananciaEmpresa()));
                break;
            case ROTACION:
                copia.sort((a, b) -> Integer.compare(b.getVecesEnTickets(), a.getVecesEnTickets()));
                break;
            default:
                copia.sort((a, b) -> Integer.compare(b.getUnidadesVendidas(), a.getUnidadesVendidas()));
        }
        adapter.actualizar(copia);
    }

    private void mostrarResumen(List<ProductoVendido> productos, int totalItems) {
        int unidades = 0;
        double recaudado = 0, ganancia = 0;
        for (ProductoVendido p : productos) {
            unidades += p.getUnidadesVendidas();
            recaudado += p.getTotalRecaudado();
            ganancia += p.getGananciaEmpresa();
        }
        txtResumen.setText(getString(R.string.resumen_reporte,
                productos.size(), unidades, recaudado, ganancia));

        txtAviso.setVisibility(totalItems >= 3000 ? View.VISIBLE : View.GONE);
        if (totalItems >= 3000) txtAviso.setText(R.string.reporte_parcial);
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