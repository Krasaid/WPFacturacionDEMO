package com.nexbytes.wpfacturaciondemo.vendedor;

import android.content.Context;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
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

import java.text.Collator;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import com.nexbytes.wpfacturaciondemo.util.CodigoProducto;

public class VenderFragment extends Fragment implements TicketAdapter.TicketListener {

    private final List<ItemTicket> ticketActual = new ArrayList<>();
    private final List<ItemStockCarrito> stockCompleto = new ArrayList<>();
    private final List<ItemStockCarrito> stockDisponibleLocal = new ArrayList<>();
    private String busquedaDisponibles = "";
    private TicketAdapter adapter;
    private StockDisponibleAdapter adapterStock;
    private Button btnCobrar;
    private ListenerRegistration listenerStock;
    private final VentasRepository ventasRepository = new VentasRepository();

    /** Id de la venta en curso: se reutiliza en cada reintento para que no se cobre dos veces. */
    private String ventaPendienteId;
    /** Mientras es true, Cobrar está bloqueado y el ticket no se puede modificar. */
    private boolean procesando;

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
        btnCobrar = view.findViewById(R.id.btn_cobrar);

        adapter = new TicketAdapter(ticketActual, this);
        recyclerViewTicket.setLayoutManager(new LinearLayoutManager(getContext()));
        recyclerViewTicket.setAdapter(adapter);

        btnCobrar.setOnClickListener(v -> confirmarVenta());

        RecyclerView recyclerStockDisponible = view.findViewById(R.id.recycler_stock_disponible);
        recyclerStockDisponible.setLayoutManager(new LinearLayoutManager(getContext(), LinearLayoutManager.HORIZONTAL, false));
        adapterStock = new StockDisponibleAdapter(stockDisponibleLocal, this::agregarAlTicket);
        recyclerStockDisponible.setAdapter(adapterStock);

        EditText editBuscar = view.findViewById(R.id.edit_buscar_disponibles);
        if (editBuscar != null) {
            editBuscar.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
                @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
                @Override public void afterTextChanged(Editable s) {
                    busquedaDisponibles = s.toString();
                    filtrarDisponibles();
                }
            });
        }

        listenerStock = FirebaseFirestore.getInstance()
                .collection("carritos").document(carritoId).collection("stock")
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null || !isAdded() || snapshot == null) return;

                    List<ItemStockCarrito> disponibles = new ArrayList<>();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        ItemStockCarrito item = ItemStockCarrito.desde(doc);
                        disponibles.add(item);
                    }

                    // Alfabético para que la búsqueda sea predecible
                    Collator collator = Collator.getInstance(Locale.forLanguageTag("es-SV"));
                    collator.setStrength(Collator.PRIMARY);
                    disponibles.sort((a, b) -> collator.compare(
                            a.getNombreProducto() != null ? a.getNombreProducto() : "",
                            b.getNombreProducto() != null ? b.getNombreProducto() : ""));

                    stockCompleto.clear();
                    stockCompleto.addAll(disponibles);
                    stockDisponibleLocal.clear();
                    stockDisponibleLocal.addAll(disponibles);
                    filtrarDisponibles();
                });

        actualizarEstadoBotonCobrar();

        // Al volver a Vender: si un cobro quedó sin confirmar, preguntar al servidor si se guardó
        String sinConfirmar = VentaSinConfirmar.obtener(requireContext(), SessionManager.getInstance().getUid());
        if (sinConfirmar != null && !procesando) {
            comprobarVentaSinConfirmar(sinConfirmar, null);
        }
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

    /** Ignora acentos y mayúsculas: "audifonos" encuentra "Audífonos". */
    private String normalizar(String texto) {
        if (texto == null) return "";
        String sinAcentos = Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        return sinAcentos.toLowerCase(Locale.forLanguageTag("es-SV")).trim();
    }

    private void agregarAlTicket(ItemStockCarrito stock) {
        if (getContext() == null || stock.getCantidadDisponible() <= 0) return;
        if (bloqueadoPorVenta()) return;
        if (comprobarAntesDeEditar(() -> agregarAlTicket(stock))) return;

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
                .setTitle(CodigoProducto.plano(requireContext(), stock.getNombreProducto(), stock.getSku()))
                .setMessage(getString(R.string.formato_stock_disponible, stock.getCantidadDisponible()))
                .setView(dialogView)
                .setPositiveButton(R.string.agregar, (dialog, which) -> {
                    if (bloqueadoPorVenta()) return;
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
                            if (item.getCantidad() != cantidadNueva) ventaPendienteId = null;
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
                        ventaPendienteId = null;
                    }
                    actualizarEstadoBotonCobrar();
                })
                .setNegativeButton(R.string.cancelar, null)
                .show();
    }

    private void eliminarDelTicketPorSku(String sku) {
        if (bloqueadoPorVenta()) return;
        if (comprobarAntesDeEditar(() -> eliminarDelTicketPorSku(sku))) return;
        for (int i = 0; i < ticketActual.size(); i++) {
            if (ticketActual.get(i).getProductoId().equals(sku)) {
                ticketActual.remove(i);
                adapter.notifyItemRemoved(i);
                ventaPendienteId = null;
                actualizarEstadoBotonCobrar();
                break;
            }
        }
    }

    /** True (y avisa) si hay una venta en curso: el ticket no se toca hasta que termine. */
    private boolean bloqueadoPorVenta() {
        if (!procesando) return false;
        if (getContext() != null) {
            Toast.makeText(getContext(), R.string.venta_en_proceso_espera, Toast.LENGTH_SHORT).show();
        }
        return true;
    }

    /**
     * Tras un error sin confirmar, el ticket no se modifica hasta saber si la venta anterior se guardó:
     * cambiarlo descarta el id y el siguiente cobro sería una venta nueva (duplicada si sí se guardó).
     * Devuelve true si lanzó la comprobación; {@code edicion} se ejecuta solo si la venta no existe.
     */
    private boolean comprobarAntesDeEditar(Runnable edicion) {
        if (getContext() == null) return false;
        String id = VentaSinConfirmar.obtener(getContext(), SessionManager.getInstance().getUid());
        if (id == null) return false;
        comprobarVentaSinConfirmar(id, edicion);
        return true;
    }

    private void comprobarVentaSinConfirmar(String ventaId, @Nullable Runnable siNoSeGuardo) {
        Context app = requireContext().getApplicationContext();
        procesando = true;
        actualizarEstadoBotonCobrar();

        ventasRepository.comprobarVenta(ventaId, new VentasRepository.ComprobacionCallback() {
            @Override
            public void onGuardada() {
                ventaRegistrada(app, ventaId, R.string.venta_anterior_registrada);
            }

            @Override
            public void onNoGuardada() {
                procesando = false;
                VentaSinConfirmar.limpiar(app);
                if (ventaId.equals(ventaPendienteId)) ventaPendienteId = null;
                if (!isAdded()) return;
                actualizarEstadoBotonCobrar();
                if (siNoSeGuardo != null) siNoSeGuardo.run();
            }

            @Override
            public void onSinRespuesta() {
                procesando = false;
                if (!isAdded()) return;
                actualizarEstadoBotonCobrar();
                Toast.makeText(getContext(), R.string.venta_anterior_sin_conexion, Toast.LENGTH_LONG).show();
            }
        });
    }

    /** La venta quedó en el servidor (cobro normal o comprobación posterior): limpiar y mostrar la factura. */
    private void ventaRegistrada(Context app, String ticketId, int mensaje) {
        procesando = false;
        ventaPendienteId = null;
        ticketActual.clear();
        VentaSinConfirmar.limpiar(app);
        if (!isAdded()) return;
        Toast.makeText(getContext(), mensaje, Toast.LENGTH_LONG).show();
        adapter.notifyDataSetChanged();
        actualizarEstadoBotonCobrar();

        DetalleFacturaDialogFragment.newInstance(ticketId, true)
                .show(getChildFragmentManager(), "detalle_factura");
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
    public void onEditarPrecio(ItemTicket item) {
        if (getContext() == null) return;
        if (bloqueadoPorVenta()) return;
        if (comprobarAntesDeEditar(() -> onEditarPrecio(item))) return;

        View vista = LayoutInflater.from(requireContext())
                .inflate(R.layout.dialog_editar_precio, null);

        EditText editPrecio = vista.findViewById(R.id.edit_precio_dialogo);
        TextView txtBase = vista.findViewById(R.id.txt_precio_base_ref);
        TextView txtError = vista.findViewById(R.id.txt_error_precio);

        editPrecio.setText(String.format(Locale.US, "%.2f", item.getPrecioVentaUnitario()));
        editPrecio.selectAll();
        txtBase.setText(getString(R.string.precio_base_referencia, item.getPrecioBaseCongelado()));

        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setTitle(CodigoProducto.plano(requireContext(), item.getNombreProducto(), item.getProductoId()))
                .setView(vista)
                .setPositiveButton(R.string.guardar, null)
                .setNegativeButton(R.string.cancelar, null)
                .create();

        if (dialog.getWindow() != null) {
            dialog.getWindow().setSoftInputMode(
                    WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        }

        dialog.setOnShowListener(d -> {
            Button btnGuardar = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            btnGuardar.setOnClickListener(v -> {
                if (bloqueadoPorVenta()) {
                    dialog.dismiss();
                    return;
                }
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

                if (precio != item.getPrecioVentaUnitario()) ventaPendienteId = null;
                item.setPrecioVentaUnitario(precio);
                item.setPrecioValido(true);

                int pos = ticketActual.indexOf(item);
                if (pos >= 0) adapter.notifyItemChanged(pos);
                actualizarEstadoBotonCobrar();

                dialog.dismiss();
            });
        });

        dialog.show();
    }

    @Override
    public void onEliminarItem(ItemTicket item) {
        eliminarDelTicketPorSku(item.getProductoId());
    }

    private void actualizarEstadoBotonCobrar() {
        double total = 0;
        boolean todosValidos = true;

        for (ItemTicket item : ticketActual) {
            if (!item.isPrecioValido()) todosValidos = false;
            total += item.getSubtotal();
        }

        ReglasVenta.EstadoCobro estado = ReglasVenta.estadoCobro(ticketActual.isEmpty(), todosValidos, procesando);
        btnCobrar.setEnabled(estado.habilitado());

        switch (estado) {
            case PROCESANDO:
                btnCobrar.setText(R.string.procesando_venta);
                break;
            case VACIO:
                btnCobrar.setText(R.string.cobrar);
                break;
            case PRECIOS_INVALIDOS:
                btnCobrar.setText(R.string.corrige_precios_invalidos);
                break;
            default:
                btnCobrar.setText(getString(R.string.cobrar_monto, total));
                break;
        }
    }

    private void confirmarVenta() {
        if (ticketActual.isEmpty() || procesando) return;

        // Mismo id en cada reintento: si el intento anterior sí se guardó, no se descuenta otra vez
        if (ventaPendienteId == null) {
            ventaPendienteId = ventasRepository.nuevoIdVenta();
        }
        String ventaId = ventaPendienteId;
        String uid = SessionManager.getInstance().getUid();
        Context app = requireContext().getApplicationContext();
        procesando = true;
        actualizarEstadoBotonCobrar();

        ventasRepository.crearTicket(ventaId, new ArrayList<>(ticketActual), new VentasRepository.VentaCallback() {
            @Override
            public void onExito(String ticketId) {
                ventaRegistrada(app, ticketId, R.string.venta_registrada_titulo);
            }

            @Override
            public void onError(String mensaje, boolean sinConfirmar) {
                // ventaPendienteId se conserva: el reintento con el mismo ticket es seguro
                procesando = false;
                if (sinConfirmar && uid != null) VentaSinConfirmar.guardar(app, uid, ventaId);
                if (!isAdded()) return;
                actualizarEstadoBotonCobrar();

                if (sinConfirmar) {
                    new AlertDialog.Builder(requireContext())
                            .setTitle(R.string.venta_sin_confirmar_titulo)
                            .setMessage(R.string.venta_sin_confirmar_mensaje)
                            .setPositiveButton(R.string.entendido, null)
                            .show();
                } else {
                    Toast.makeText(getContext(), getString(R.string.error_venta, mensaje), Toast.LENGTH_LONG).show();
                }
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
