package com.nexbytes.wpfacturaciondemo.vendedor;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.SessionManager;
import com.nexbytes.wpfacturaciondemo.inventario.ItemStockCarrito;

import java.text.Collator;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class VenderFragment extends Fragment implements TicketAdapter.TicketListener {

    private TicketViewModel ticketVM;
    private List<ItemStockCarrito> stockCompleto = new ArrayList<>();
    private String busquedaDisponibles = "";
    private StockDisponibleAdapter adapterStock;
    private TicketAdapter adapter;
    private TextView txtTicketVacio;
    private Button btnCobrar;
    private ListenerRegistration listenerStock;
    private boolean editandoPrecio = false;
    private final VentasRepository ventasRepository = new VentasRepository();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_vender, container, false);

        ticketVM = new ViewModelProvider(requireActivity()).get(TicketViewModel.class);

        String carritoId = SessionManager.getInstance().getCarritoActivoId();
        
        if (carritoId == null || carritoId.isEmpty()) {
            // Admin sin carrito asignado: no puede vender
            view.findViewById(R.id.contenedor_venta).setVisibility(View.GONE);
            TextView aviso = view.findViewById(R.id.txt_sin_carrito);
            aviso.setVisibility(View.VISIBLE);
            aviso.setText(R.string.asigna_carrito_para_vender);
            return view;
        }

        RecyclerView recyclerViewTicket = view.findViewById(R.id.recycler_ticket);
        txtTicketVacio = view.findViewById(R.id.txt_ticket_vacio);
        btnCobrar = view.findViewById(R.id.btn_cobrar);

        adapter = new TicketAdapter(ticketVM.getItems(), this);
        recyclerViewTicket.setLayoutManager(new LinearLayoutManager(getContext()));
        recyclerViewTicket.setItemAnimator(null);
        recyclerViewTicket.setAdapter(adapter);

        ticketVM.getTicket().observe(getViewLifecycleOwner(), items -> {
            adapter.actualizar(items);
            actualizarEstadoBotonCobrar();
        });

        btnCobrar.setOnClickListener(v -> confirmarVenta());

        RecyclerView recyclerStockDisponible = view.findViewById(R.id.recycler_stock_disponible);
        recyclerStockDisponible.setLayoutManager(new LinearLayoutManager(getContext(), LinearLayoutManager.HORIZONTAL, false));

        adapterStock = new StockDisponibleAdapter(new ArrayList<>(), this::agregarAlTicket);
        recyclerStockDisponible.setAdapter(adapterStock);

        EditText editBuscar = view.findViewById(R.id.edit_buscar_disponibles);
        editBuscar.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                busquedaDisponibles = s.toString();
                filtrarDisponibles();
            }
        });

        editBuscar.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                List<ItemStockCarrito> visibles = adapterStock.getItems();
                if (visibles.size() == 1) {
                    agregarAlTicket(visibles.get(0));
                    editBuscar.setText("");
                }
                return true;
            }
            return false;
        });

        listenerStock = FirebaseFirestore.getInstance()
                .collection("carritos").document(carritoId).collection("stock")
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null || !isAdded() || snapshot == null) return;
                    if (editandoPrecio) return;   // no repintar mientras el vendedor escribe

                    List<ItemStockCarrito> disponibles = new ArrayList<>();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        ItemStockCarrito item = ItemStockCarrito.desde(doc);
                        if (item.getCantidadDisponible() > 0) {
                            disponibles.add(item);
                        }
                    }

                    Collator collator = Collator.getInstance(Locale.forLanguageTag("es-SV"));
                    collator.setStrength(Collator.PRIMARY);
                    disponibles.sort((a, b) -> collator.compare(
                            a.getNombreProducto() != null ? a.getNombreProducto() : "",
                            b.getNombreProducto() != null ? b.getNombreProducto() : ""));

                    stockCompleto = disponibles;
                    filtrarDisponibles();
                });

        actualizarEstadoBotonCobrar();
        return view;
    }

    private void filtrarDisponibles() {
        String query = normalizar(busquedaDisponibles);
        List<ItemStockCarrito> filtrados = new ArrayList<>();

        for (ItemStockCarrito item : stockCompleto) {
            if (query.isEmpty()
                    || normalizar(item.getNombreProducto()).contains(query)
                    || normalizar(item.getSku()).contains(query)) {
                filtrados.add(item);
            }
        }
        if (adapterStock != null) {
            adapterStock.actualizar(filtrados);
        }
    }

    private String normalizar(String texto) {
        if (texto == null) return "";
        String sinAcentos = Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        return sinAcentos.toLowerCase(Locale.forLanguageTag("es-SV")).trim();
    }

    private void agregarAlTicket(ItemStockCarrito stock) {
        if (getContext() == null) return;

        View dialogView = LayoutInflater.from(getContext()).inflate(R.layout.dialog_restock, null);
        EditText editCantidad = dialogView.findViewById(R.id.edit_cantidad_restock);
        editCantidad.setHint(R.string.cantidad_a_vender);

        int cantidadActualEnTicket = ticketVM.cantidadEnTicket(stock.getSku());

        if (cantidadActualEnTicket > 0) {
            editCantidad.setText(String.valueOf(cantidadActualEnTicket));
        }

        new AlertDialog.Builder(getContext())
                .setTitle(stock.getNombreProducto())
                .setMessage(getString(R.string.formato_stock_disponible, stock.getCantidadDisponible()))
                .setView(dialogView)
                .setPositiveButton(R.string.agregar, (dialog, which) -> {
                    int cantidadNueva = (int) parseLongSeguro(editCantidad.getText().toString());

                    if (!ticketVM.agregarOActualizar(stock, cantidadNueva)) {
                        Toast.makeText(getContext(), R.string.stock_insuficiente, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(R.string.cancelar, null)
                .show();
    }

    private long parseLongSeguro(String texto) {
        try { return Long.parseLong(texto); } catch (NumberFormatException e) { return 0; }
    }

    @Override
    public void onEditarPrecio(ItemTicket item) {
        View vista = LayoutInflater.from(getContext())
                .inflate(R.layout.dialog_editar_precio, null);

        EditText editPrecio = vista.findViewById(R.id.edit_precio_dialogo);
        TextView txtBase = vista.findViewById(R.id.txt_precio_base_ref);
        TextView txtError = vista.findViewById(R.id.txt_error_precio);

        editPrecio.setText(String.format(Locale.US, "%.2f", item.getPrecioVentaUnitario()));
        editPrecio.selectAll();
        txtBase.setText(getString(R.string.precio_base_referencia, item.getPrecioBaseCongelado()));

        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setTitle(item.getNombreProducto())
                .setView(vista)
                .setPositiveButton(R.string.guardar, null)
                .setNegativeButton(R.string.cancelar, null)
                .create();

        // El teclado abre solo y se mantiene: estamos fuera del RecyclerView
        dialog.getWindow().setSoftInputMode(
                android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);

        dialog.setOnShowListener(d -> {
            Button btnGuardarBoton = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            btnGuardarBoton.setOnClickListener(v -> {
                double precio;
                try {
                    precio = Double.parseDouble(editPrecio.getText().toString());
                } catch (NumberFormatException e) {
                    txtError.setVisibility(View.VISIBLE);
                    txtError.setText(R.string.precio_invalido);
                    return;
                }

                if (precio < item.getPrecioBaseCongelado()) {
                    txtError.setVisibility(View.VISIBLE);
                    txtError.setText(getString(R.string.error_precio_bajo,
                            item.getPrecioBaseCongelado()));
                    return;
                }

                item.setPrecioVentaUnitario(precio);
                item.setPrecioValido(true);

                ticketVM.notificarCambio();
                actualizarEstadoBotonCobrar();

                dialog.dismiss();
            });
        });

        dialog.show();
    }

    @Override
    public void onEditarCantidad(ItemTicket item) {
        ItemStockCarrito stockAsociado = null;
        for (ItemStockCarrito stock : stockCompleto) {
            if (stock.getSku().equals(item.getProductoId())) {
                stockAsociado = stock;
                break;
            }
        }

        if (stockAsociado != null) {
            agregarAlTicket(stockAsociado);
        } else {
            Toast.makeText(getContext(), R.string.producto_no_disponible, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onEliminarItem(ItemTicket item) {
        ticketVM.eliminarPorSku(item.getProductoId());
    }

    private void actualizarEstadoBotonCobrar() {
        List<ItemTicket> items = ticketVM.getItems();
        double total = 0;
        boolean todosValidos = true;

        for (ItemTicket item : items) {
            if (!item.isPrecioValido()) todosValidos = false;
            total += item.getSubtotal();
        }

        boolean puedeCobrar = !items.isEmpty() && todosValidos;
        btnCobrar.setEnabled(puedeCobrar);

        if (txtTicketVacio != null) {
            txtTicketVacio.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
        }

        if (items.isEmpty()) {
            btnCobrar.setText(R.string.cobrar);
        } else if (!todosValidos) {
            btnCobrar.setText(R.string.corrige_precios_invalidos);
        } else {
            btnCobrar.setText(getString(R.string.cobrar_monto, total));
        }
    }

    private void confirmarVenta() {
        List<ItemTicket> items = ticketVM.getItems();
        if (items.isEmpty()) return;

        btnCobrar.setEnabled(false);
        Toast.makeText(getContext(), "Procesando venta...", Toast.LENGTH_SHORT).show();

        ventasRepository.crearTicket(new ArrayList<>(items), new VentasRepository.VentaCallback() {
            @Override
            public void onExito(String ticketId) {
                if (!isAdded()) return;
                Toast.makeText(getContext(), "Venta guardada correctamente", Toast.LENGTH_SHORT).show();
                ticketVM.limpiar();
                actualizarEstadoBotonCobrar();

                DetalleFacturaDialogFragment.newInstance(ticketId, true)
                        .show(getChildFragmentManager(), "detalle_factura");
            }

            @Override
            public void onError(String mensaje) {
                if (!isAdded()) return;
                btnCobrar.setEnabled(true);
                Toast.makeText(getContext(), "Error: " + mensaje, Toast.LENGTH_LONG).show();
            }
        });
    }

    /** True si hay productos en el ticket sin cobrar. */
    public boolean tieneTicketPendiente() {
        return ticketVM != null && ticketVM.tieneItems();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (listenerStock != null) listenerStock.remove();
    }
}
