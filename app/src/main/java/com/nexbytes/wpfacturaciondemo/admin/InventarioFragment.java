package com.nexbytes.wpfacturaciondemo.admin;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.firestore.ListenerRegistration;
import com.google.android.material.chip.ChipGroup;
import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.inventario.InventarioRepository;
import com.nexbytes.wpfacturaciondemo.inventario.ProductoInventario;
import com.nexbytes.wpfacturaciondemo.util.ErroresFirestore;
import com.nexbytes.wpfacturaciondemo.util.EstadoListaHelper;

import java.text.Collator;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class InventarioFragment extends Fragment implements InventarioAdapter.OnAccionProductoListener {

    private final InventarioRepository repository = new InventarioRepository();
    private ListenerRegistration listenerRegistration;
    /** Solo se escucha cuando el admin abre el filtro "Inactivos". */
    private ListenerRegistration listenerInactivos;
    private List<ProductoInventario> productosInactivos = new ArrayList<>();
    private boolean inactivosCargados;
    private InventarioAdapter adapter;
    private EstadoListaHelper estado;
    private TextView txtContador;

    private List<ProductoInventario> productosCompletos = new ArrayList<>();
    private String textoBusqueda = "";
    private int filtroStock = R.id.filtro_stock_todos;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_inventario, container, false);
        if (savedInstanceState != null) {
            filtroStock = savedInstanceState.getInt("filtro_stock", R.id.filtro_stock_todos);
            textoBusqueda = savedInstanceState.getString("busqueda_inventario", "");
        }

        RecyclerView recyclerView = view.findViewById(R.id.recycler_inventario);
        recyclerView.setLayoutManager(new LinearLayoutManager(getContext()));
        adapter = new InventarioAdapter(new ArrayList<>(), this);
        recyclerView.setAdapter(adapter);

        estado = new EstadoListaHelper(view, recyclerView);
        txtContador = view.findViewById(R.id.txt_contador_productos);

        EditText editBuscar = view.findViewById(R.id.edit_buscar_producto);
        editBuscar.setText(textoBusqueda);
        editBuscar.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                textoBusqueda = s.toString();
                aplicarFiltro();
            }
        });

        ChipGroup filtros = view.findViewById(R.id.chips_stock_inventario);
        filtros.check(filtroStock);
        filtros.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            filtroStock = checkedIds.get(0);
            if (filtroStock == R.id.filtro_stock_inactivos) observarInactivos();
            aplicarFiltro();
        });

        view.findViewById(R.id.btn_revisar_duplicados).setOnClickListener(v ->
                startActivity(new Intent(getContext(), RevisarDuplicadosActivity.class)));

        view.findViewById(R.id.fab_agregar_producto).setOnClickListener(v ->
                startActivity(new Intent(getContext(), AgregarProductoActivity.class)));

        return view;
    }

    @Override
    public void onStart() {
        super.onStart();
        estado.mostrarCargando();

        listenerRegistration = repository.observarProductosActivos(
            new InventarioRepository.ProductosCallback() {
                @Override
                public void onCambio(List<ProductoInventario> productos) {
                    if (!isAdded()) return;

                    Collator collator = Collator.getInstance(Locale.forLanguageTag("es-SV"));
                    collator.setStrength(Collator.PRIMARY);
                    productos.sort((a, b) -> collator.compare(
                            a.getNombre() != null ? a.getNombre() : "",
                            b.getNombre() != null ? b.getNombre() : ""));

                    productosCompletos = productos;
                    actualizarNombres();
                    aplicarFiltro();
                }

                @Override
                public void onError(Exception e) {
                    if (!isAdded()) return;
                    estado.mostrarError(ErroresFirestore.traducir(requireContext(), e),
                            () -> { /* el listener reintenta solo al volver a onStart */ });
                }
            });

        // El filtro se conserva al rotar o volver: si es "Inactivos", hay que escucharlos de nuevo
        if (filtroStock == R.id.filtro_stock_inactivos) observarInactivos();
    }

    private void observarInactivos() {
        if (listenerInactivos != null) return;
        listenerInactivos = repository.observarProductosInactivos(new InventarioRepository.ProductosCallback() {
            @Override
            public void onCambio(List<ProductoInventario> productos) {
                if (!isAdded()) return;
                Collator collator = Collator.getInstance(Locale.forLanguageTag("es-SV"));
                collator.setStrength(Collator.PRIMARY);
                productos.sort((a, b) -> collator.compare(
                        a.getNombre() != null ? a.getNombre() : "",
                        b.getNombre() != null ? b.getNombre() : ""));
                productosInactivos = productos;
                inactivosCargados = true;
                actualizarNombres();
                aplicarFiltro();
            }

            @Override
            public void onError(Exception e) {
                if (!isAdded()) return;
                estado.mostrarError(ErroresFirestore.traducir(requireContext(), e), () -> { });
            }
        });
    }

    /** Para mostrar el nombre del producto con el que se fusionó uno inactivo. */
    private void actualizarNombres() {
        Map<String, String> nombres = new HashMap<>();
        for (ProductoInventario p : productosInactivos) nombres.put(p.getSku(), p.getNombre());
        for (ProductoInventario p : productosCompletos) nombres.put(p.getSku(), p.getNombre());
        adapter.setNombresPorSku(nombres);
    }

    private void aplicarFiltro() {
        if (filtroStock == R.id.filtro_stock_inactivos) {
            aplicarFiltroInactivos();
            return;
        }
        String query = normalizar(textoBusqueda);
        List<ProductoInventario> filtrados = new ArrayList<>();
        for (ProductoInventario p : productosCompletos) {
            boolean coincideStock = filtroStock == R.id.filtro_stock_todos
                    || (filtroStock == R.id.filtro_stock_disponibles && p.getStockAlmacen() > 0)
                    || (filtroStock == R.id.filtro_stock_agotados && p.getStockAlmacen() <= 0);
            if (coincideStock && (query.isEmpty()
                    || normalizar(p.getNombre()).contains(query)
                    || normalizar(p.getSku()).contains(query))) {
                filtrados.add(p);
            }
        }

        adapter.actualizar(filtrados);
        actualizarContador(filtrados.size());

        if (productosCompletos.isEmpty()) {
            estado.mostrarVacio(R.string.sin_productos_inventario, R.drawable.ic_inventario);
        } else if (filtrados.isEmpty()) {
            int mensaje = !query.isEmpty() ? R.string.sin_resultados_filtro_inventario
                    : filtroStock == R.id.filtro_stock_agotados
                    ? R.string.sin_agotados_inventario : R.string.sin_disponibles_inventario;
            estado.mostrarVacio(mensaje, R.drawable.ic_inventario);
        } else {
            estado.mostrarContenido();
        }
    }

    private void aplicarFiltroInactivos() {
        if (!inactivosCargados) {
            estado.mostrarCargando();
            return;
        }
        String query = normalizar(textoBusqueda);
        List<ProductoInventario> filtrados = new ArrayList<>();
        for (ProductoInventario p : productosInactivos) {
            if (query.isEmpty() || normalizar(p.getNombre()).contains(query) || normalizar(p.getSku()).contains(query)) {
                filtrados.add(p);
            }
        }
        adapter.actualizar(filtrados);
        txtContador.setText(getString(R.string.contador_inactivos, filtrados.size(), productosInactivos.size()));

        if (productosInactivos.isEmpty()) {
            estado.mostrarVacio(R.string.sin_inactivos_inventario, R.drawable.ic_inventario);
        } else if (filtrados.isEmpty()) {
            estado.mostrarVacio(R.string.sin_resultados_filtro_inventario, R.drawable.ic_inventario);
        } else {
            estado.mostrarContenido();
        }
    }

    private String normalizar(String texto) {
        if (texto == null) return "";
        String sinAcentos = Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        return sinAcentos.toLowerCase(Locale.forLanguageTag("es-SV")).trim();
    }

    private void actualizarContador(int mostrados) {
        int total = productosCompletos.size();
        if (mostrados == total) {
            txtContador.setText(getResources().getQuantityString(
                    R.plurals.productos_en_inventario, total, total));
        } else {
            txtContador.setText(getString(R.string.mostrando_de_total, mostrados, total));
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("filtro_stock", filtroStock);
        outState.putString("busqueda_inventario", textoBusqueda);
    }

    @Override
    public void onStop() {
        super.onStop();
        if (listenerRegistration != null) listenerRegistration.remove();
        if (listenerInactivos != null) {
            listenerInactivos.remove();
            listenerInactivos = null;
            inactivosCargados = false;
        }
    }

    @Override
    public void onEditar(ProductoInventario producto) {
        Intent intent = new Intent(getContext(), AgregarProductoActivity.class);
        intent.putExtra(AgregarProductoActivity.EXTRA_SKU_EDITAR, producto.getSku());
        intent.putExtra(AgregarProductoActivity.EXTRA_NOMBRE_ACTUAL, producto.getNombre());
        intent.putExtra(AgregarProductoActivity.EXTRA_PRECIO_ACTUAL, producto.getPrecioBase());
        intent.putExtra(AgregarProductoActivity.EXTRA_DESCUENTO_MAX_ACTUAL, producto.getDescuentoMax());
        startActivity(intent);
    }

    @Override
    public void onReactivar(ProductoInventario producto) {
        if (getContext() == null) return;
        new AlertDialog.Builder(getContext())
                .setTitle(R.string.reactivar_titulo)
                .setMessage(getString(R.string.reactivar_mensaje, producto.getNombre(), producto.getStockAlmacen()))
                .setPositiveButton(R.string.reactivar, (dialog, which) ->
                        repository.reactivarProducto(producto.getSku(), new InventarioRepository.SimpleCallback() {
                            @Override public void onExito() {
                                if (isAdded()) Toast.makeText(getContext(),
                                        getString(R.string.producto_reactivado, producto.getNombre()), Toast.LENGTH_SHORT).show();
                            }
                            @Override public void onError(String mensaje) {
                                if (isAdded()) Toast.makeText(getContext(), mensaje, Toast.LENGTH_SHORT).show();
                            }
                        }))
                .setNegativeButton(R.string.cancelar, null)
                .show();
    }

    @Override
    public void onEnviarACarrito(ProductoInventario producto) {
        EnviarACarritoDialogFragment.newInstance(producto)
                .show(getChildFragmentManager(), "enviar_carrito");
    }

    @Override
    public void onEliminar(ProductoInventario producto) {
        if (getContext() == null) return;
        new AlertDialog.Builder(getContext())
                .setTitle(R.string.eliminar_producto)
                .setMessage(getString(R.string.confirmar_eliminar_producto, producto.getNombre()))
                .setPositiveButton(R.string.eliminar, (dialog, which) ->
                        repository.eliminarProducto(producto.getSku(), new InventarioRepository.SimpleCallback() {
                            @Override public void onExito() { }
                            @Override public void onError(String mensaje) {
                                // Puede decir dónde quedan unidades y qué hacer: va en un diálogo
                                if (!isAdded()) return;
                                new AlertDialog.Builder(requireContext())
                                        .setTitle(R.string.baja_no_se_pudo)
                                        .setMessage(mensaje)
                                        .setPositiveButton(R.string.entendido, null)
                                        .show();
                            }
                        }))
                .setNegativeButton(R.string.cancelar, null)
                .show();
    }

    @Override
    public void onAgregarStock(ProductoInventario producto) {
        if (getContext() == null) return;
        View dialogView = LayoutInflater.from(getContext()).inflate(R.layout.dialog_restock, null);
        EditText editCantidad = dialogView.findViewById(R.id.edit_cantidad_restock);

        new AlertDialog.Builder(getContext())
                .setTitle(getString(R.string.agregar_stock_a, producto.getNombre()))
                .setView(dialogView)
                .setPositiveButton(R.string.agregar, (dialog, which) -> {
                    long cantidad = parseLongSeguro(editCantidad.getText().toString());
                    if (cantidad <= 0) return;
                    repository.agregarStockAlmacen(producto.getSku(), cantidad, new InventarioRepository.SimpleCallback() {
                        @Override public void onExito() { }
                        @Override public void onError(String mensaje) {
                            if (isAdded()) Toast.makeText(getContext(), mensaje, Toast.LENGTH_SHORT).show();
                        }
                    });
                })
                .setNegativeButton(R.string.cancelar, null)
                .show();
    }

    private long parseLongSeguro(String texto) {
        try { return Long.parseLong(texto); } catch (NumberFormatException e) { return 0; }
    }
}
