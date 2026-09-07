package com.nexbytes.wpfacturaciondemo.admin;

import android.app.Dialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.inventario.InventarioRepository;
import com.nexbytes.wpfacturaciondemo.inventario.ProductoInventario;

import java.util.ArrayList;
import java.util.List;

public class TransferirStockDialogFragment extends DialogFragment {

    private static final String ARG_CARRITO_ID = "carrito_id";
    private final InventarioRepository repository = new InventarioRepository();
    private final List<ProductoInventario> productosDisponibles = new ArrayList<>();

    public static TransferirStockDialogFragment newInstance(String carritoId) {
        TransferirStockDialogFragment fragment = new TransferirStockDialogFragment();
        Bundle args = new Bundle();
        args.putString(ARG_CARRITO_ID, carritoId);
        fragment.setArguments(args);
        return fragment;
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        if (getContext() == null) return super.onCreateDialog(savedInstanceState);

        View view = LayoutInflater.from(getContext()).inflate(R.layout.dialog_transferir_stock, null);
        Spinner spinnerProducto = view.findViewById(R.id.spinner_producto);
        EditText editCantidad = view.findViewById(R.id.edit_cantidad_transferir);
        String carritoId = getArguments() != null ? getArguments().getString(ARG_CARRITO_ID) : "";

        FirebaseFirestore.getInstance().collection("inventario_maestro")
                .whereEqualTo("activo", true)
                .get()
                .addOnSuccessListener(snapshot -> {
                    if (getContext() == null || snapshot == null) return;
                    productosDisponibles.clear();
                    List<String> nombres = new ArrayList<>();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        ProductoInventario p = ProductoInventario.desde(doc);
                        productosDisponibles.add(p);
                        nombres.add(p.getNombre() + " (disp: " + p.getStockAlmacen() + ")");
                    }
                    ArrayAdapter<String> adapter = new ArrayAdapter<>(getContext(),
                            android.R.layout.simple_spinner_dropdown_item, nombres);
                    spinnerProducto.setAdapter(adapter);
                });

        return new AlertDialog.Builder(getContext())
                .setTitle(R.string.transferir_stock)
                .setView(view)
                .setPositiveButton(R.string.transferir, (dialog, which) -> {
                    int posSeleccionada = spinnerProducto.getSelectedItemPosition();
                    if (posSeleccionada < 0 || posSeleccionada >= productosDisponibles.size()) return;

                    ProductoInventario producto = productosDisponibles.get(posSeleccionada);
                    long cantidad = parseLongSeguro(editCantidad.getText().toString());

                    if (cantidad <= 0) {
                        Toast.makeText(getContext(), R.string.cantidad_invalida, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (cantidad > producto.getStockAlmacen()) {
                        Toast.makeText(getContext(), R.string.stock_insuficiente, Toast.LENGTH_SHORT).show();
                        return;
                    }

                    if (carritoId != null) {
                        repository.transferirStockACarrito(producto.getSku(), carritoId, cantidad,
                                new InventarioRepository.SimpleCallback() {
                                    @Override public void onExito() {
                                        if (getContext() != null) {
                                            Toast.makeText(getContext(), R.string.stock_transferido, Toast.LENGTH_SHORT).show();
                                        }
                                    }
                                    @Override public void onError(String mensaje) {
                                        if (getContext() != null) {
                                            Toast.makeText(getContext(), mensaje, Toast.LENGTH_SHORT).show();
                                        }
                                    }
                                });
                    }
                })
                .setNegativeButton(R.string.cancelar, null)
                .create();
    }

    private long parseLongSeguro(String texto) {
        try { return Long.parseLong(texto); } catch (NumberFormatException e) { return 0; }
    }
}