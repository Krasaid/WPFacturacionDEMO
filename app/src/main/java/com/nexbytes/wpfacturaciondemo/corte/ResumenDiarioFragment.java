package com.nexbytes.wpfacturaciondemo.corte;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.SessionManager;
import com.nexbytes.wpfacturaciondemo.util.ErroresFirestore;
import com.nexbytes.wpfacturaciondemo.util.EstadoListaHelper;
import com.nexbytes.wpfacturaciondemo.util.FechaUtils;
import com.nexbytes.wpfacturaciondemo.vendedor.DetalleFacturaDialogFragment;
import com.nexbytes.wpfacturaciondemo.vendedor.FacturaRepository;
import com.nexbytes.wpfacturaciondemo.vendedor.Venta;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

public class ResumenDiarioFragment extends Fragment
        implements FacturaDesgloseAdapter.OnFacturaClickListener {

    private static final String ARG_ES_ADMIN = "es_admin";
    private static final String ARG_CARRITO_ID = "carrito_id";

    private final CorteDiarioRepository repository = new CorteDiarioRepository();
    private final FacturaRepository facturaRepository = new FacturaRepository();
    private final List<DocumentSnapshot> carritosDisponibles = new ArrayList<>();
    private String filtroCarritoActual = null; // null = todos
    private boolean esAdmin;

    private TextView txtTotal, txtCantidad, txtGananciaEmpresa, txtGananciaVendedor, txtAvisoParcial, txtContadorSinImprimir;
    private TextView txtCostoMercaderia, txtGananciaNeta, txtAvisoCosto;
    private android.widget.ImageView imgAvisoCosto;
    private View contenedorDesglose, contenedorDesgloseVendedores;
    private CarritoResumenAdapter adapterCarritos;
    private ResumenVendedorAdapter adapterVendedores;
    private FacturaDesgloseAdapter adapterDesglose;
    private EstadoListaHelper estado;

    public static ResumenDiarioFragment newInstance(boolean esAdmin, @Nullable String carritoId) {
        ResumenDiarioFragment fragment = new ResumenDiarioFragment();
        Bundle args = new Bundle();
        args.putBoolean(ARG_ES_ADMIN, esAdmin);
        args.putString(ARG_CARRITO_ID, carritoId);
        fragment.setArguments(args);
        return fragment;
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_resumen_diario, container, false);

        esAdmin = getArguments() != null && getArguments().getBoolean(ARG_ES_ADMIN);
        filtroCarritoActual = getArguments() != null ? getArguments().getString(ARG_CARRITO_ID) : null;

        txtTotal = view.findViewById(R.id.txt_total_vendido);
        txtCantidad = view.findViewById(R.id.txt_cantidad_ventas);
        txtGananciaEmpresa = view.findViewById(R.id.txt_ganancia_empresa);
        txtGananciaVendedor = view.findViewById(R.id.txt_ganancia_vendedor);
        txtCostoMercaderia = view.findViewById(R.id.txt_costo_mercaderia);
        txtGananciaNeta = view.findViewById(R.id.txt_ganancia_neta);
        txtAvisoCosto = view.findViewById(R.id.txt_aviso_costo);
        imgAvisoCosto = view.findViewById(R.id.img_aviso_costo);
        txtAvisoParcial = view.findViewById(R.id.txt_aviso_parcial);
        txtContadorSinImprimir = view.findViewById(R.id.txt_contador_sin_imprimir);
        contenedorDesglose = view.findViewById(R.id.contenedor_desglose);
        contenedorDesgloseVendedores = view.findViewById(R.id.contenedor_desglose_vendedores);

        RecyclerView recyclerCarritos = view.findViewById(R.id.recycler_desglose_carritos);
        if (esAdmin) {
            recyclerCarritos.setLayoutManager(new LinearLayoutManager(getContext()));
            adapterCarritos = new CarritoResumenAdapter(new ArrayList<>(), carritoId -> {
                if (getView() != null) {
                    ChipGroup chipGroup = getView().findViewById(R.id.chip_group_carritos);
                    if (chipGroup != null) {
                        for (int i = 0; i < chipGroup.getChildCount(); i++) {
                            Chip chip = (Chip) chipGroup.getChildAt(i);
                            if (carritoId.equals(chip.getTag())) {
                                chip.setChecked(true);
                                break;
                            }
                        }
                    }
                }
            });
            recyclerCarritos.setAdapter(adapterCarritos);

            view.findViewById(R.id.scroll_filtro_carritos).setVisibility(View.VISIBLE);
            cargarChipsDeCarritos(view);
        }

        RecyclerView recyclerVendedores = view.findViewById(R.id.recycler_desglose_vendedores);
        if (recyclerVendedores != null) {
            recyclerVendedores.setLayoutManager(new LinearLayoutManager(getContext()));
            adapterVendedores = new ResumenVendedorAdapter(new ArrayList<>());
            recyclerVendedores.setAdapter(adapterVendedores);
        }

        RecyclerView recyclerFacturas = view.findViewById(R.id.recycler_facturas_desglose);
        recyclerFacturas.setLayoutManager(new LinearLayoutManager(getContext()));
        adapterDesglose = new FacturaDesgloseAdapter(new ArrayList<>(), this);
        recyclerFacturas.setAdapter(adapterDesglose);

        estado = new EstadoListaHelper(view, null);

        cargarResumen();

        return view;
    }

    @Override
    public void onVerDetalle(Venta venta) {
        DetalleFacturaDialogFragment.newInstance(venta.getId(), false)
                .show(getChildFragmentManager(), "detalle_factura");
    }

    private void cargarChipsDeCarritos(View view) {
        ChipGroup chipGroup = view.findViewById(R.id.chip_group_carritos);

        FirebaseFirestore.getInstance().collection("carritos")
                .orderBy("nombre")
                .get()
                .addOnSuccessListener(snapshot -> {
                    if (!isAdded() || snapshot == null) return;

                    carritosDisponibles.clear();
                    carritosDisponibles.addAll(snapshot.getDocuments());
                    chipGroup.removeAllViews();

                    Chip chipTodos = crearChip(getString(R.string.todos_los_carritos), null);
                    chipTodos.setChecked(true);
                    chipGroup.addView(chipTodos);

                    for (DocumentSnapshot doc : carritosDisponibles) {
                        String nombre = doc.getString("nombre");
                        chipGroup.addView(crearChip(
                                nombre != null ? nombre : doc.getId(), doc.getId()));
                    }

                    chipGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
                        if (checkedIds.isEmpty()) return;
                        Chip seleccionado = group.findViewById(checkedIds.get(0));
                        if (seleccionado != null) {
                            filtroCarritoActual = (String) seleccionado.getTag();
                            if (getParentFragment() != null) {
                                new ViewModelProvider(getParentFragment()).get(CorteViewModel.class)
                                        .setCarritoFiltro(filtroCarritoActual);
                            }
                            cargarResumen();
                        }
                    });
                });
    }

    private Chip crearChip(String texto, @Nullable String carritoIdTag) {
        Chip chip = new Chip(requireContext());
        chip.setText(texto);
        chip.setTag(carritoIdTag);
        chip.setCheckable(true);
        chip.setCheckedIconVisible(true);
        chip.setId(View.generateViewId());
        return chip;
    }

    private void cargarResumen() {
        estado.mostrarCargando();
        if (getView() != null) {
            getView().findViewById(R.id.contenedor_datos_resumen).setVisibility(View.GONE);
        }

        repository.obtenerResumenDelDia(filtroCarritoActual, new CorteDiarioRepository.ResumenCallback() {
            @Override
            public void onExito(ResumenDiario resumen) {
                if (!isAdded()) return;

                estado.mostrarContenido();
                if (getView() != null) {
                    getView().findViewById(R.id.contenedor_datos_resumen).setVisibility(View.VISIBLE);
                }

                pintarResumen(resumen);

                boolean mostrarDesglose = esAdmin && filtroCarritoActual == null;
                contenedorDesglose.setVisibility(mostrarDesglose ? View.VISIBLE : View.GONE);
                if (mostrarDesglose) {
                    cargarDesglosePorCarrito();
                    if (contenedorDesgloseVendedores != null) contenedorDesgloseVendedores.setVisibility(View.GONE);
                } else if (filtroCarritoActual != null) {
                    cargarDesglosePorVendedor(filtroCarritoActual);
                } else {
                    if (contenedorDesgloseVendedores != null) contenedorDesgloseVendedores.setVisibility(View.GONE);
                }

                cargarFacturasDelDia();
            }

            @Override
            public void onError(Exception e) {
                if (!isAdded()) return;
                estado.mostrarError(ErroresFirestore.traducir(requireContext(), e),
                        () -> cargarResumen());
            }
        });
    }

    private void cargarDesglosePorVendedor(String carritoId) {
        Date[] rango = FechaUtils.rangoDia(
                Calendar.getInstance().get(Calendar.YEAR),
                Calendar.getInstance().get(Calendar.MONTH),
                Calendar.getInstance().get(Calendar.DAY_OF_MONTH));

        FirebaseFirestore.getInstance().collection("ventas")
                .whereEqualTo("carrito_id", carritoId)
                .whereGreaterThanOrEqualTo("timestamp", new com.google.firebase.Timestamp(rango[0]))
                .whereLessThan("timestamp", new com.google.firebase.Timestamp(rango[1]))
                .get()
                .addOnSuccessListener(snapshot -> {
                    if (!isAdded() || snapshot == null) return;

                    Map<String, ResumenVendedor> mapa = new HashMap<>();

                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        Venta v = Venta.desde(doc);
                        if (v.isAnulada()) continue;

                        String uid = v.getVendedorId();
                        if (uid == null) continue;

                        ResumenVendedor rv = mapa.get(uid);
                        if (rv == null) {
                            rv = new ResumenVendedor(uid, v.getVendedorNombre());
                            mapa.put(uid, rv);
                        }
                        rv.acumular(v);
                    }

                    List<ResumenVendedor> lista = new ArrayList<>(mapa.values());
                    lista.sort((a, b) -> Double.compare(b.getTotalVendido(), a.getTotalVendido()));

                    if (adapterVendedores != null) {
                        adapterVendedores.actualizar(lista);
                    }
                    if (contenedorDesgloseVendedores != null) {
                        contenedorDesgloseVendedores.setVisibility(
                                lista.size() > 1 ? View.VISIBLE : View.GONE);
                    }
                });
    }

    private void cargarFacturasDelDia() {
        String vendedorFiltro = esAdmin ? null : SessionManager.getInstance().getUid();

        facturaRepository.obtenerFacturasDelDia(vendedorFiltro, filtroCarritoActual,
                new FacturaRepository.FacturasCallback() {
                    @Override
                    public void onExito(List<Venta> facturas) {
                        if (!isAdded()) return;

                        facturaRepository.obtenerItemsDelDiaAgrupados(filtroCarritoActual,
                                new FacturaRepository.ItemsPorTicketCallback() {
                                    @Override
                                    public void onExito(Map<String, List<Venta.ItemVenta>> mapa) {
                                        if (!isAdded()) return;
                                        adapterDesglose.actualizar(facturas, mapa);
                                        mostrarContadorSinImprimir(facturas);
                                        if (esAdmin) pintarGananciaNeta(facturas);
                                    }

                                    @Override
                                    public void onError(Exception e) {
                                        if (!isAdded()) return;
                                        adapterDesglose.actualizar(facturas, new HashMap<>());
                                        if (esAdmin) pintarGananciaNeta(facturas);
                                    }
                                });
                    }

                    @Override
                    public void onError(Exception e) {
                        if (isAdded()) {
                            Toast.makeText(getContext(),
                                    ErroresFirestore.traducir(requireContext(), e), Toast.LENGTH_SHORT).show();
                        }
                    }
                });
    }

    private void mostrarContadorSinImprimir(List<Venta> facturas) {
        int sinImprimir = 0;
        for (Venta v : facturas) if (!v.isImpreso()) sinImprimir++;

        if (sinImprimir > 0) {
            txtContadorSinImprimir.setVisibility(View.VISIBLE);
            txtContadorSinImprimir.setText(getResources().getQuantityString(
                    R.plurals.facturas_sin_imprimir, sinImprimir, sinImprimir));
        } else {
            txtContadorSinImprimir.setVisibility(View.GONE);
        }
    }

    private void pintarResumen(ResumenDiario r) {
        txtTotal.setText(getString(R.string.formato_total, r.getTotalVendido()));
        txtCantidad.setText(getResources().getQuantityString(
                R.plurals.ventas_realizadas, r.getCantidadVentas(), r.getCantidadVentas()));
        txtGananciaEmpresa.setText(getString(R.string.formato_ganancia_empresa, r.getGananciaEmpresa()));
        txtGananciaVendedor.setText(getString(R.string.formato_ganancia_vendedor, r.getGananciaVendedor()));

        if (r.getCantidadVentas() == 0) {
            if (getView() != null) {
                getView().findViewById(R.id.contenedor_datos_resumen).setVisibility(View.GONE);
            }
            estado.mostrarVacio(R.string.sin_ventas_hoy, R.drawable.ic_trending_up);
        }
    }

    private void pintarGananciaNeta(List<Venta> facturas) {
        double costo = 0, gananciaNeta = 0;
        boolean hayIncompletos = false;

        for (Venta v : facturas) {
            if (v.isAnulada()) continue;
            costo += v.getCostoTotal();
            gananciaNeta += v.getGananciaNetaTotal();
            if (v.isCostoIncompleto()) hayIncompletos = true;
        }

        txtCostoMercaderia.setText(getString(R.string.formato_total, costo));
        txtGananciaNeta.setText(getString(R.string.formato_total, gananciaNeta));

        // El aviso hace visible que la cifra no es definitiva
        imgAvisoCosto.setVisibility(hayIncompletos ? View.VISIBLE : View.GONE);
        txtAvisoCosto.setVisibility(hayIncompletos ? View.VISIBLE : View.GONE);
        if (hayIncompletos) {
            txtAvisoCosto.setText(R.string.costo_incompleto_aviso);
        }
    }

    private void cargarDesglosePorCarrito() {
        FirebaseFirestore.getInstance().collection("carritos").get()
                .addOnSuccessListener(snapshot -> {
                    if (snapshot == null) return;
                    List<DocumentSnapshot> carritos = snapshot.getDocuments();
                    if (carritos.isEmpty() || !isAdded()) return;

                    List<ResumenCarrito> resultados = Collections.synchronizedList(new ArrayList<>());
                    AtomicInteger pendientes = new AtomicInteger(carritos.size());
                    AtomicInteger fallidos = new AtomicInteger(0);

                    for (DocumentSnapshot carritoDoc : carritos) {
                        String cId = carritoDoc.getId();
                        String nombre = carritoDoc.getString("nombre");

                        repository.obtenerResumenDelDia(cId, new CorteDiarioRepository.ResumenCallback() {
                            @Override
                            public void onExito(ResumenDiario resumen) {
                                resultados.add(new ResumenCarrito(cId, nombre, resumen));
                                verificarFin();
                            }

                            @Override
                            public void onError(Exception e) {
                                fallidos.incrementAndGet();
                                verificarFin();
                            }

                            private void verificarFin() {
                                if (pendientes.decrementAndGet() != 0 || !isAdded()) return;

                                resultados.sort((a, b) -> Double.compare(
                                        b.getResumen().getTotalVendido(), a.getResumen().getTotalVendido()));
                                adapterCarritos.actualizar(resultados);

                                if (fallidos.get() > 0) {
                                    txtAvisoParcial.setVisibility(View.VISIBLE);
                                    txtAvisoParcial.setText(getString(R.string.desglose_incompleto, fallidos.get()));
                                }
                            }
                        });
                    }
                });
    }
}