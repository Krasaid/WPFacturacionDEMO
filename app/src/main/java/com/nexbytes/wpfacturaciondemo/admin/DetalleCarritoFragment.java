package com.nexbytes.wpfacturaciondemo.admin;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.inventario.InventarioRepository;
import com.nexbytes.wpfacturaciondemo.inventario.ItemStockCarrito;

import java.util.ArrayList;
import java.util.List;

public class DetalleCarritoFragment extends Fragment implements StockCarritoAdapter.OnStockAccionListener {

    private static final String ARG_CARRITO_ID = "carrito_id";
    private static final String ARG_NOMBRE = "nombre";

    private final InventarioRepository repository = new InventarioRepository();
    private String carritoId;
    private ListenerRegistration listenerRegistration;

    public static DetalleCarritoFragment newInstance(String carritoId, String nombre) {
        DetalleCarritoFragment fragment = new DetalleCarritoFragment();
        Bundle args = new Bundle();
        args.putString(ARG_CARRITO_ID, carritoId);
        args.putString(ARG_NOMBRE, nombre);
        fragment.setArguments(args);
        return fragment;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_detalle_carrito, container, false);
        carritoId = getArguments() != null ? getArguments().getString(ARG_CARRITO_ID) : "";

        RecyclerView recyclerView = view.findViewById(R.id.recycler_stock_carrito);
        recyclerView.setLayoutManager(new LinearLayoutManager(getContext()));

        StockCarritoAdapter adapter = new StockCarritoAdapter(new ArrayList<>(), this);
        recyclerView.setAdapter(adapter);

        String nombreCarrito = getArguments() != null ? getArguments().getString(ARG_NOMBRE) : null;
        // "Movimientos de este carrito": la Bitácora de stock filtrada por el carrito
        view.findViewById(R.id.btn_historial_carrito).setOnClickListener(v -> {
            if (getActivity() instanceof AdminHomeActivity) {
                ((AdminHomeActivity) getActivity()).abrirBitacora(null, carritoId);
            }
        });

        FloatingActionButton fab = view.findViewById(R.id.fab_transferir_stock);
        fab.setOnClickListener(v -> TransferirStockDialogFragment.newInstance(carritoId, nombreCarrito)
                .show(getChildFragmentManager(), "transferir_stock"));

        if (carritoId != null && !carritoId.isEmpty()) {
            listenerRegistration = FirebaseFirestore.getInstance()
                    .collection("carritos").document(carritoId).collection("stock")
                    .addSnapshotListener((snapshot, error) -> {
                        if (error != null || !isAdded() || snapshot == null) return;
                        List<ItemStockCarrito> items = new ArrayList<>();
                        for (DocumentSnapshot doc : snapshot.getDocuments()) {
                            items.add(ItemStockCarrito.desde(doc));
                        }
                        adapter.actualizar(items);
                    });
        }

        return view;
    }

    @Override
    public void onRetirarStock(ItemStockCarrito item) {
        if (!isAdded() || getContext() == null) return;

        if (item.getCantidadDisponible() <= 0) {
            mostrarDialogoRetiro(item, getString(R.string.confirmar_retiro_sin_stock, item.getNombreProducto()));
            return;
        }

        // Lee el almacén para poder mostrar el total resultante
        FirebaseFirestore.getInstance().collection("inventario_maestro")
                .document(item.getSku()).get()
                .addOnSuccessListener(doc -> {
                    if (!isAdded()) return;

                    Long sa = doc.exists() ? doc.getLong("stock_almacen") : null;
                    long enAlmacen = sa != null ? sa : 0;
                    long resultado = enAlmacen + item.getCantidadDisponible();

                    mostrarDialogoRetiro(item, getString(R.string.confirmar_retiro_detallado,
                            item.getNombreProducto(),
                            item.getCantidadDisponible(),
                            resultado));
                })
                .addOnFailureListener(e -> {
                    if (isAdded()) {
                        mostrarDialogoRetiro(item, getString(R.string.confirmar_retiro_con_stock,
                                item.getNombreProducto(), item.getCantidadDisponible()));
                    }
                });
    }

    @Override
    public void onVerHistorial(ItemStockCarrito item) {
        if (!isAdded()) return;
        HistorialMovimientosDialogFragment.delProducto(carritoId, item.getSku(), item.getNombreProducto())
                .show(getChildFragmentManager(), "historial_movimientos");
    }

    private void mostrarDialogoRetiro(ItemStockCarrito item, String mensaje) {
        if (!isAdded() || getContext() == null) return;

        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.retirar_del_carrito)
                .setMessage(mensaje)
                .setPositiveButton(R.string.retirar, (d, w) -> retirar(item))
                .setNegativeButton(R.string.cancelar, null)
                .show();
    }

    private void retirar(ItemStockCarrito item) {
        repository.retirarStockDeCarrito(item.getSku(), carritoId,
                new InventarioRepository.SimpleCallback() {
                    @Override
                    public void onExito() {
                        if (!isAdded() || getContext() == null) return;
                        Toast.makeText(getContext(),
                                getString(R.string.producto_retirado, item.getNombreProducto()),
                                Toast.LENGTH_SHORT).show();
                    }

                    @Override
                    public void onError(String mensaje) {
                        if (!isAdded() || getContext() == null) return;
                        Toast.makeText(getContext(), mensaje, Toast.LENGTH_LONG).show();
                    }
                });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (listenerRegistration != null) listenerRegistration.remove();
    }
}