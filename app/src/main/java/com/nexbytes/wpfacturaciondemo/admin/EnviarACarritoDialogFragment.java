package com.nexbytes.wpfacturaciondemo.admin;

import android.app.Dialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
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
import java.util.concurrent.atomic.AtomicInteger;
import com.nexbytes.wpfacturaciondemo.util.CodigoProducto;

public class EnviarACarritoDialogFragment extends DialogFragment {

    private static final String ARG_SKU = "sku";
    private static final String ARG_NOMBRE = "nombre";
    private static final String ARG_STOCK = "stock";

    private final InventarioRepository repository = new InventarioRepository();
    private final List<DocumentSnapshot> carritos = new ArrayList<>();

    public static EnviarACarritoDialogFragment newInstance(ProductoInventario producto) {
        EnviarACarritoDialogFragment f = new EnviarACarritoDialogFragment();
        Bundle args = new Bundle();
        args.putString(ARG_SKU, producto.getSku());
        args.putString(ARG_NOMBRE, producto.getNombre());
        args.putLong(ARG_STOCK, producto.getStockAlmacen());
        f.setArguments(args);
        return f;
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(Bundle savedInstanceState) {
        View view = LayoutInflater.from(getContext()).inflate(R.layout.dialog_enviar_carrito, null);

        String sku = getArguments() != null ? getArguments().getString(ARG_SKU) : "";
        String nombre = getArguments() != null ? getArguments().getString(ARG_NOMBRE) : "";
        long stockDisponible = getArguments() != null ? getArguments().getLong(ARG_STOCK) : 0;

        TextView txtDisponible = view.findViewById(R.id.txt_stock_bodega);
        Spinner spinnerCarrito = view.findViewById(R.id.spinner_carrito_destino);
        EditText editCantidad = view.findViewById(R.id.edit_cantidad_enviar);

        txtDisponible.setText(getString(R.string.disponible_en_bodega, stockDisponible));
        cargarCarritos(spinnerCarrito, sku);

        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setTitle(getString(R.string.enviar_producto_a_carrito, CodigoProducto.plano(requireContext(), nombre, sku)))
                .setView(view)
                .setPositiveButton(R.string.enviar, null)
                .setNegativeButton(R.string.cancelar, null)
                .create();

        dialog.setOnShowListener(d -> {
            Button btnEnviar = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            ControlEnvio control = new ControlEnvio(this, repository, dialog, spinnerCarrito, editCantidad);
            control.comprobarPendiente();

            btnEnviar.setOnClickListener(v -> {
                if (control.reintentar()) return;

                int pos = spinnerCarrito.getSelectedItemPosition();
                if (pos < 0 || pos >= carritos.size()) return;

                long cantidad = parseLongSeguro(editCantidad.getText().toString());
                if (cantidad <= 0) {
                    editCantidad.setError(getString(R.string.cantidad_invalida));
                    return;
                }
                if (cantidad > stockDisponible) {
                    editCantidad.setError(getString(R.string.stock_insuficiente_bodega, stockDisponible));
                    return;
                }

                String carritoId = carritos.get(pos).getId();
                String nombreCarritoDoc = carritos.get(pos).getString("nombre");
                String nombreCarrito = nombreCarritoDoc != null ? nombreCarritoDoc : carritoId;

                ConfirmarEnvio.mostrar(requireContext(), cantidad, CodigoProducto.plano(requireContext(), nombre, sku),
                        nombreCarrito, () ->
                        control.enviar(sku, nombre, carritoId, cantidad, () -> {
                            Toast.makeText(getContext(),
                                    getString(R.string.enviado_a_carrito, cantidad, nombreCarrito),
                                    Toast.LENGTH_LONG).show();
                            dialog.dismiss();
                        }));
            });
        });

        return dialog;
    }

    private void cargarCarritos(Spinner spinner, String sku) {
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        db.collection("carritos").get()
                .addOnSuccessListener(snapshot -> {
                    if (!isAdded() || snapshot == null) return;

                    carritos.clear();
                    carritos.addAll(snapshot.getDocuments());
                    List<String> nombres = new ArrayList<>();
                    for (DocumentSnapshot doc : carritos) {
                        String nombre = doc.getString("nombre");
                        nombres.add(nombre != null ? nombre : doc.getId());
                    }

                    spinner.setAdapter(new ArrayAdapter<>(requireContext(),
                            android.R.layout.simple_spinner_dropdown_item, nombres));

                    mostrarStockActualPorCarrito(spinner, sku, nombres);
                });
    }

    private void mostrarStockActualPorCarrito(Spinner spinner, String sku, List<String> nombresBase) {
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        AtomicInteger pendientes = new AtomicInteger(carritos.size());
        List<String> nombres = new ArrayList<>(nombresBase);

        if (carritos.isEmpty()) return;

        for (int i = 0; i < carritos.size(); i++) {
            final int indice = i;
            db.collection("carritos").document(carritos.get(i).getId())
                    .collection("stock").document(sku).get()
                    .addOnCompleteListener(task -> {
                        if (task.isSuccessful() && task.getResult() != null && task.getResult().exists()) {
                            Long actual = task.getResult().getLong("cantidad_disponible");
                            nombres.set(indice, nombresBase.get(indice) + " (tiene " + (actual != null ? actual : 0) + ")");
                        }
                        if (pendientes.decrementAndGet() == 0 && isAdded()) {
                            // setAdapter vuelve a la posición 0: se restaura el carrito elegido, por id (F7)
                            String elegido = carritoElegido(spinner);
                            spinner.setAdapter(new ArrayAdapter<>(requireContext(),
                                    android.R.layout.simple_spinner_dropdown_item, nombres));
                            int posicion = posicionDe(elegido);
                            if (posicion >= 0) spinner.setSelection(posicion, false);
                        }
                    });
        }
    }

    /** Id del carrito elegido. El adaptador se arma en el mismo orden que la lista de carritos. */
    @Nullable
    private String carritoElegido(Spinner spinner) {
        int posicion = spinner.getSelectedItemPosition();
        return posicion >= 0 && posicion < carritos.size() ? carritos.get(posicion).getId() : null;
    }

    private int posicionDe(@Nullable String carritoId) {
        if (carritoId == null) return -1;
        for (int i = 0; i < carritos.size(); i++) {
            if (carritoId.equals(carritos.get(i).getId())) return i;
        }
        return -1;
    }

    private long parseLongSeguro(String t) {
        try { return Long.parseLong(t); } catch (NumberFormatException e) { return 0; }
    }
}