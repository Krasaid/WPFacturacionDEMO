package com.nexbytes.wpfacturaciondemo.vendedor;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.SessionManager;
import com.nexbytes.wpfacturaciondemo.inventario.ItemStockCarrito;

import java.util.ArrayList;
import java.util.List;

public class VenderFragment extends Fragment implements TicketAdapter.TicketListener {

    private final List<ItemTicket> ticketActual = new ArrayList<>();
    private final List<ItemStockCarrito> stockDisponibleLocal = new ArrayList<>();
    private TicketAdapter adapter;
    private TextView txtTotal;
    private Button btnCobrar;
    private ListenerRegistration listenerStock;
    private final VentasRepository ventasRepository = new VentasRepository();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_vender, container, false);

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
        txtTotal = view.findViewById(R.id.txt_total_ticket);
        btnCobrar = view.findViewById(R.id.btn_cobrar);

        adapter = new TicketAdapter(ticketActual, this);
        recyclerViewTicket.setLayoutManager(new LinearLayoutManager(getContext()));
        recyclerViewTicket.setAdapter(adapter);

        btnCobrar.setOnClickListener(v -> confirmarVenta());

        RecyclerView recyclerStockDisponible = view.findViewById(R.id.recycler_stock_disponible);
        recyclerStockDisponible.setLayoutManager(new LinearLayoutManager(getContext(), LinearLayoutManager.HORIZONTAL, false));

        listenerStock = FirebaseFirestore.getInstance()
                .collection("carritos").document(carritoId).collection("stock")
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null || !isAdded() || snapshot == null) return;

                    stockDisponibleLocal.clear();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        ItemStockCarrito item = ItemStockCarrito.desde(doc);
                        if (item.getCantidadDisponible() > 0) {
                            stockDisponibleLocal.add(item);
                        }
                    }
                    recyclerStockDisponible.setAdapter(
                            new StockDisponibleAdapter(stockDisponibleLocal, this::agregarAlTicket));
                });

        actualizarEstadoBotonCobrar();
        return view;
    }

    private void agregarAlTicket(ItemStockCarrito stock) {
        if (getContext() == null) return;

        View dialogView = LayoutInflater.from(getContext()).inflate(R.layout.dialog_restock, null);
        EditText editCantidad = dialogView.findViewById(R.id.edit_cantidad_restock);
        editCantidad.setHint(R.string.cantidad_a_vender);

        int cantidadActualEnTicket = 0;
        for (ItemTicket item : ticketActual) {
            if (item.getProductoId().equals(stock.getSku())) {
                cantidadActualEnTicket = item.getCantidad();
                break;
            }
        }

        if (cantidadActualEnTicket > 0) {
            editCantidad.setText(String.valueOf(cantidadActualEnTicket));
        }

        new AlertDialog.Builder(getContext())
                .setTitle(stock.getNombreProducto())
                .setMessage(getString(R.string.formato_stock_disponible, stock.getCantidadDisponible()))
                .setView(dialogView)
                .setPositiveButton(R.string.agregar, (dialog, which) -> {
                    long cantidadNueva = parseLongSeguro(editCantidad.getText().toString());

                    if (cantidadNueva <= 0) {
                        eliminarDelTicketPorSku(stock.getSku());
                        return;
                    }

                    if (cantidadNueva > stock.getCantidadDisponible()) {
                        Toast.makeText(getContext(), R.string.stock_insuficiente, Toast.LENGTH_SHORT).show();
                        return;
                    }

                    boolean encontrado = false;
                    for (int i = 0; i < ticketActual.size(); i++) {
                        ItemTicket item = ticketActual.get(i);
                        if (item.getProductoId().equals(stock.getSku())) {
                            item.setCantidad((int) cantidadNueva);
                            if (stock.getDescuentoMax() > 0) {
                                item.setDescuentoAplicado((int) stock.getDescuentoMax());
                            }
                            adapter.notifyItemChanged(i);
                            encontrado = true;
                            break;
                        }
                    }

                    if (!encontrado) {
                        ItemTicket nuevoItem = new ItemTicket(stock.getSku(), stock.getNombreProducto(),
                                stock.getPrecioBaseCongelado(), (int) cantidadNueva, stock.getDescuentoMax());
                        if (stock.getDescuentoMax() > 0) {
                            nuevoItem.setDescuentoAplicado((int) stock.getDescuentoMax());
                        }
                        ticketActual.add(nuevoItem);
                        adapter.notifyItemInserted(ticketActual.size() - 1);
                    }
                    actualizarEstadoBotonCobrar();
                })
                .setNegativeButton(R.string.cancelar, null)
                .show();
    }

    private void eliminarDelTicketPorSku(String sku) {
        for (int i = 0; i < ticketActual.size(); i++) {
            if (ticketActual.get(i).getProductoId().equals(sku)) {
                ticketActual.remove(i);
                adapter.notifyItemRemoved(i);
                actualizarEstadoBotonCobrar();
                break;
            }
        }
    }

    private long parseLongSeguro(String texto) {
        try { return Long.parseLong(texto); } catch (NumberFormatException e) { return 0; }
    }

    @Override
    public void onValidezCambiada() {
        actualizarEstadoBotonCobrar();
    }

    @Override
    public void onEditarCantidad(ItemTicket item) {
        ItemStockCarrito stockAsociado = null;
        for (ItemStockCarrito stock : stockDisponibleLocal) {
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
        eliminarDelTicketPorSku(item.getProductoId());
    }

    private void actualizarEstadoBotonCobrar() {
        boolean ticketVacio = ticketActual.isEmpty();
        boolean todosValidos = true;
        double total = 0;

        for (ItemTicket item : ticketActual) {
            if (!item.isPrecioValido()) {
                todosValidos = false;
            }
            total += item.getSubtotal();
        }

        boolean puedeCobrar = !ticketVacio && todosValidos;
        btnCobrar.setEnabled(puedeCobrar);

        if (todosValidos) {
            txtTotal.setText(getString(R.string.formato_total, total));
        } else {
            txtTotal.setText(R.string.corrige_precios_invalidos);
        }
    }

    private void confirmarVenta() {
        if (ticketActual.isEmpty()) return;

        btnCobrar.setEnabled(false);
        Toast.makeText(getContext(), "Procesando venta...", Toast.LENGTH_SHORT).show();

        ventasRepository.crearTicket(ticketActual, new VentasRepository.VentaCallback() {
            @Override
            public void onExito(String ticketId) {
                if (!isAdded()) return;
                Toast.makeText(getContext(), "Venta guardada correctamente", Toast.LENGTH_SHORT).show();
                ticketActual.clear();
                adapter.notifyDataSetChanged();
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
        return ticketActual != null && !ticketActual.isEmpty();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (listenerStock != null) listenerStock.remove();
    }
}