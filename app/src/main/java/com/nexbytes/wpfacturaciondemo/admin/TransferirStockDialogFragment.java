package com.nexbytes.wpfacturaciondemo.admin;

import android.app.Dialog;
import android.os.Bundle;
import android.text.SpannableStringBuilder;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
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
import com.nexbytes.wpfacturaciondemo.util.CodigoProducto;

public class TransferirStockDialogFragment extends DialogFragment {

    private static final String ARG_CARRITO_ID = "carrito_id";
    private static final String ARG_NOMBRE_CARRITO = "nombre_carrito";
    private final InventarioRepository repository = new InventarioRepository();
    private final List<ProductoInventario> productosDisponibles = new ArrayList<>();

    public static TransferirStockDialogFragment newInstance(String carritoId, @Nullable String nombreCarrito) {
        TransferirStockDialogFragment fragment = new TransferirStockDialogFragment();
        Bundle args = new Bundle();
        args.putString(ARG_CARRITO_ID, carritoId);
        args.putString(ARG_NOMBRE_CARRITO, nombreCarrito);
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
        String nombreArgumento = getArguments() != null ? getArguments().getString(ARG_NOMBRE_CARRITO) : null;
        String nombreCarrito = nombreArgumento != null ? nombreArgumento : carritoId;

        FirebaseFirestore.getInstance().collection("inventario_maestro")
                .whereEqualTo("activo", true)
                .get()
                .addOnSuccessListener(snapshot -> {
                    if (getContext() == null || snapshot == null) return;
                    productosDisponibles.clear();
                    List<CharSequence> nombres = new ArrayList<>();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        ProductoInventario p = ProductoInventario.desde(doc);
                        productosDisponibles.add(p);
                        nombres.add(new SpannableStringBuilder(
                                CodigoProducto.conNombre(getContext(), p.getNombre(), p.getSku()))
                                .append(getString(R.string.transferir_disponible, p.getStockAlmacen())));
                    }
                    ArrayAdapter<CharSequence> adapter = new ArrayAdapter<>(getContext(),
                            android.R.layout.simple_spinner_dropdown_item, nombres);
                    spinnerProducto.setAdapter(adapter);
                });

        AlertDialog dialog = new AlertDialog.Builder(getContext())
                .setTitle(R.string.transferir_stock)
                .setView(view)
                .setPositiveButton(R.string.transferir, null)
                .setNegativeButton(R.string.cancelar, null)
                .create();

        // El diálogo se cierra solo al terminar: si el carrito tiene otro precio hay que preguntar antes
        dialog.setOnShowListener(d -> {
            Button btnTransferir = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            ControlEnvio control = new ControlEnvio(this, repository, dialog, spinnerProducto, editCantidad);
            control.comprobarPendiente();

            btnTransferir.setOnClickListener(v -> {
                if (control.reintentar()) return;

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
                if (carritoId == null) return;

                ConfirmarEnvio.mostrar(requireContext(), cantidad,
                        CodigoProducto.plano(requireContext(), producto.getNombre(), producto.getSku()), nombreCarrito, () ->
                        control.enviar(producto.getSku(), producto.getNombre(), carritoId, cantidad, () -> {
                            Toast.makeText(getContext(), R.string.stock_transferido, Toast.LENGTH_SHORT).show();
                            dialog.dismiss();
                        }));
            });
        });
        return dialog;
    }

    private long parseLongSeguro(String texto) {
        try { return Long.parseLong(texto); } catch (NumberFormatException e) { return 0; }
    }
}