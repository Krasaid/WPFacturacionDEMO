package com.nexbytes.wpfacturaciondemo.admin;

import android.app.DatePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.chip.Chip;
import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.inventario.BitacoraRepository;
import com.nexbytes.wpfacturaciondemo.inventario.CuadreInventario;
import com.nexbytes.wpfacturaciondemo.inventario.CuadreRepository;
import com.nexbytes.wpfacturaciondemo.inventario.FiltroBitacora;
import com.nexbytes.wpfacturaciondemo.util.Config;
import com.nexbytes.wpfacturaciondemo.util.EstadoListaHelper;
import com.nexbytes.wpfacturaciondemo.util.TextoFallo;
import com.nexbytes.wpfacturaciondemo.vendedor.DetalleFacturaDialogFragment;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;

/**
 * Cuadre de inventario de un carrito o de la bodega en un rango (por defecto, últimos 7 días): una
 * fila por producto con Inicial + Recibido − Vendido + Anulado − Retirado = Debería haber contra lo que
 * hay. Las diferencias van arriba. Solo lectura.
 */
public class CuadreFragment extends Fragment {

    private final BitacoraRepository bitacora = new BitacoraRepository();
    private final CuadreRepository repository = new CuadreRepository();
    private EstadoListaHelper estado;
    private TextView txtResumen;
    private TextView txtAviso;
    private Chip chipFechas;
    private Spinner spinnerLugar;
    private Adaptador adapter;

    @Nullable private BitacoraRepository.Catalogos catalogos;
    /** Carritos del selector; después va la bodega. */
    private final List<String> carritos = new ArrayList<>();
    @Nullable private String carritoId;
    private boolean bodega;
    private Date desde = TextoCuadre.desdePorDefecto();
    @Nullable private Date hasta;
    @Nullable private CuadreRepository.Resultado resultado;
    private int generacion;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_cuadre, container, false);
        RecyclerView recycler = view.findViewById(R.id.recycler_cuadre);
        recycler.setLayoutManager(new LinearLayoutManager(getContext()));
        adapter = new Adaptador();
        recycler.setAdapter(adapter);
        estado = new EstadoListaHelper(view, recycler);
        txtResumen = view.findViewById(R.id.txt_resumen_cuadre);
        txtAviso = view.findViewById(R.id.txt_aviso_cuadre);
        chipFechas = view.findViewById(R.id.chip_fechas_cuadre);
        chipFechas.setOnClickListener(v -> elegirFechas());
        spinnerLugar = view.findViewById(R.id.spinner_lugar_cuadre);
        view.findViewById(R.id.btn_compartir_cuadre).setOnClickListener(v -> compartir());
        pintarFechas();
        cargarLugares();
        return view;
    }

    private void cargarLugares() {
        estado.mostrarCargando();
        int mia = ++generacion;
        bitacora.cargarCatalogos(new BitacoraRepository.CatalogosCallback() {
            @Override public void onExito(BitacoraRepository.Catalogos c) {
                if (!isAdded() || mia != generacion) return;
                catalogos = c;
                carritos.clear();
                carritos.addAll(c.carritos.keySet());
                carritos.sort((a, b) -> c.nombreCarrito(a).compareToIgnoreCase(c.nombreCarrito(b)));
                List<String> etiquetas = new ArrayList<>();
                for (String id : carritos) etiquetas.add(c.nombreCarrito(id));
                etiquetas.add(getString(R.string.bitacora_bodega));
                spinnerLugar.setAdapter(new ArrayAdapter<>(requireContext(),
                        android.R.layout.simple_spinner_dropdown_item, etiquetas));
                spinnerLugar.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                    @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                        bodega = pos >= carritos.size();
                        carritoId = bodega ? null : carritos.get(pos);
                        calcular();
                    }
                    @Override public void onNothingSelected(AdapterView<?> p) {}
                });
                if (carritos.isEmpty()) {
                    bodega = true;
                    calcular();
                }
            }
            @Override public void onError(Exception e) {
                if (!isAdded() || mia != generacion) return;
                estado.mostrarError(TextoFallo.deCarga(requireContext(), e, R.string.cuadre_error),
                        CuadreFragment.this::cargarLugares);
            }
        });
    }

    private void calcular() {
        if (getContext() == null) return;
        estado.mostrarCargando();
        txtResumen.setText(R.string.cuadre_calculando);
        txtAviso.setVisibility(View.GONE);
        int mia = ++generacion;
        repository.cuadrar(bodega ? null : carritoId, desde, hasta, ContextCompat.getMainExecutor(requireContext()),
                new CuadreRepository.Callback() {
                    @Override public void onAvance(String paso) {}

                    @Override public void onTerminado(CuadreRepository.Resultado r) {
                        if (!isAdded() || mia != generacion) return;
                        resultado = r;
                        txtResumen.setText(TextoCuadre.resumen(requireContext(), r));
                        // Ventas sin registro en la bitácora: las hizo un teléfono con una versión antigua
                        txtAviso.setVisibility(r.ventasSinMovimiento > 0 ? View.VISIBLE : View.GONE);
                        adapter.mostrar(r);
                        if (r.filas.isEmpty()) estado.mostrarVacio(R.string.cuadre_vacio, R.drawable.ic_inventario);
                        else estado.mostrarContenido();
                    }

                    @Override public void onError(Exception e) {
                        if (!isAdded() || mia != generacion) return;
                        if (Config.DEBUG) android.util.Log.e("WP_CUADRE", "Error al calcular el cuadre", e);
                        txtResumen.setText("");
                        estado.mostrarError(TextoFallo.deCarga(requireContext(), e, R.string.cuadre_error),
                                CuadreFragment.this::calcular);
                    }
                });
    }

    // ---------------------------------------------------------------- fechas

    private void pintarFechas() {
        String fin = hasta != null ? TextoCuadre.diaCorto(new Date(hasta.getTime() - 1)) : getString(R.string.cuadre_hoy);
        chipFechas.setText(getString(R.string.cuadre_fechas_chip, TextoCuadre.diaCorto(desde), fin));
    }

    private void elegirFechas() {
        Context ctx = requireContext();
        View vista = LayoutInflater.from(ctx).inflate(R.layout.dialog_fechas_cuadre, null);
        Date[] nuevoDesde = {desde};
        Date[] nuevoHasta = {hasta};
        Button btnDesde = vista.findViewById(R.id.btn_desde_cuadre);
        Button btnHasta = vista.findViewById(R.id.btn_hasta_cuadre);
        Runnable pintar = () -> {
            btnDesde.setText(TextoBitacora.fecha(nuevoDesde[0]));
            btnHasta.setText(nuevoHasta[0] != null ? TextoBitacora.fecha(new Date(nuevoHasta[0].getTime() - 1))
                    : getString(R.string.cuadre_hoy));
        };
        pintar.run();
        btnDesde.setOnClickListener(v -> fecha(nuevoDesde[0], d -> {
            nuevoDesde[0] = FiltroBitacora.inicioDelDia(d, 0);
            pintar.run();
        }));
        btnHasta.setOnClickListener(v -> fecha(nuevoHasta[0] != null ? new Date(nuevoHasta[0].getTime() - 1) : new Date(), d -> {
            Date finDelDia = FiltroBitacora.inicioDelDia(d, 1);
            nuevoHasta[0] = finDelDia.after(new Date()) ? null : finDelDia;
            pintar.run();
        }));
        vista.findViewById(R.id.btn_ultimos_7_cuadre).setOnClickListener(v -> {
            nuevoDesde[0] = TextoCuadre.desdePorDefecto();
            nuevoHasta[0] = null;
            pintar.run();
        });
        new AlertDialog.Builder(ctx)
                .setTitle(R.string.cuadre_titulo)
                .setView(vista)
                .setPositiveButton(R.string.bitacora_aplicar, (d, w) -> {
                    desde = nuevoDesde[0];
                    hasta = nuevoHasta[0];
                    pintarFechas();
                    calcular();
                })
                .setNegativeButton(R.string.cancelar, null)
                .show();
    }

    private interface AlElegir { void fecha(Date d); }

    private void fecha(Date inicial, AlElegir alElegir) {
        Calendar c = Calendar.getInstance();
        c.setTime(inicial);
        new DatePickerDialog(requireContext(), (p, anio, mes, dia) -> {
            Calendar elegido = Calendar.getInstance();
            elegido.set(anio, mes, dia, 12, 0, 0);
            alElegir.fecha(elegido.getTime());
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show();
    }

    // ---------------------------------------------------------------- compartir y detalle

    private void compartir() {
        if (resultado == null || getContext() == null) return;
        Intent envio = new Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, getString(R.string.cuadre_titulo))
                .putExtra(Intent.EXTRA_TEXT, TextoCuadre.compartir(requireContext(), resultado));
        startActivity(Intent.createChooser(envio, getString(R.string.cuadre_compartir)));
    }

    private void detalle(CuadreInventario.Fila f) {
        if (resultado == null || getContext() == null) return;
        Context ctx = requireContext();
        View vista = LayoutInflater.from(ctx).inflate(R.layout.dialog_cuadre_detalle, null);
        ((TextView) vista.findViewById(R.id.txt_cuentas_detalle_cuadre)).setText(TextoCuadre.cuentas(ctx, f, bodegaDe(resultado)));
        List<String> frases = new ArrayList<>();
        for (CuadreInventario.Evento e : f.operaciones) frases.add(TextoCuadre.operacion(ctx, e, bodegaDe(resultado)));
        if (frases.isEmpty()) frases.add(getString(R.string.cuadre_sin_operaciones));
        ListView lista = vista.findViewById(R.id.lista_operaciones_cuadre);
        lista.setAdapter(new ArrayAdapter<>(ctx, android.R.layout.simple_list_item_1, frases));
        lista.setOnItemClickListener((p, v, pos, id) -> {
            if (pos >= f.operaciones.size()) return;
            CuadreInventario.Evento e = f.operaciones.get(pos);
            if (e.ventaId != null) {
                DetalleFacturaDialogFragment.newInstance(e.ventaId, false).show(getChildFragmentManager(), "detalle_factura");
            }
        });
        TextView txtFinal = vista.findViewById(R.id.txt_final_cuadre);
        txtFinal.setText(TextoCuadre.finalDeFila(ctx, f));
        txtFinal.setTextColor(ContextCompat.getColor(ctx, colorEstado(f)));
        new AlertDialog.Builder(ctx)
                .setTitle(getString(R.string.bitacora_fila_lugar,
                        TextoBitacora.productoPlano(ctx, f.productoId, resultado.catalogos),
                        TextoCuadre.lugar(ctx, resultado.carritoId, resultado.catalogos)))
                .setView(vista)
                .setPositiveButton(R.string.cerrar, null)
                .show();
    }

    private static boolean bodegaDe(CuadreRepository.Resultado r) {
        return r.carritoId == null;
    }

    private static int colorEstado(CuadreInventario.Fila f) {
        if (!f.tieneReferencia()) return R.color.gris_texto_secundario;
        return f.tieneDiferencia() ? R.color.rojo_texto : R.color.verde_ok;
    }

    private final class Adaptador extends RecyclerView.Adapter<Adaptador.Fila> {
        private final List<CuadreInventario.Fila> filas = new ArrayList<>();
        @Nullable private CuadreRepository.Resultado r;

        void mostrar(CuadreRepository.Resultado r) {
            this.r = r;
            filas.clear();
            filas.addAll(r.filas);
            notifyDataSetChanged();
        }

        @NonNull @Override
        public Fila onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new Fila(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_cuadre, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull Fila h, int position) {
            CuadreInventario.Fila f = filas.get(position);
            Context ctx = h.itemView.getContext();
            h.producto.setText(TextoBitacora.producto(ctx, f.productoId, r.catalogos));
            h.estado.setText(TextoCuadre.estado(ctx, f));
            h.estado.setTextColor(ContextCompat.getColor(ctx, colorEstado(f)));
            h.cuentas.setText(TextoCuadre.cuentas(ctx, f, bodegaDe(r)));
            String nota = TextoCuadre.nota(ctx, f, r.catalogos);
            h.nota.setVisibility(nota != null ? View.VISIBLE : View.GONE);
            h.nota.setText(nota);
            h.itemView.setBackgroundColor(f.tieneDiferencia() ? ContextCompat.getColor(ctx, R.color.fondo_no_cuadra) : 0);
            h.itemView.setOnClickListener(v -> detalle(f));
        }

        @Override public int getItemCount() { return filas.size(); }

        final class Fila extends RecyclerView.ViewHolder {
            final TextView producto, estado, cuentas, nota;
            Fila(View v) {
                super(v);
                producto = v.findViewById(R.id.txt_producto_cuadre);
                estado = v.findViewById(R.id.txt_estado_cuadre);
                cuentas = v.findViewById(R.id.txt_cuentas_cuadre);
                nota = v.findViewById(R.id.txt_nota_cuadre);
            }
        }
    }
}
