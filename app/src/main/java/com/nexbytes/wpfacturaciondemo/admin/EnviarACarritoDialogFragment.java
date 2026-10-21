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
import com.nexbytes.wpfacturaciondemo.inventario.PreciosEnvio;
import com.nexbytes.wpfacturaciondemo.inventario.ProductoInventario;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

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
                .setTitle(getString(R.string.enviar_producto_a_carrito, nombre))
                .setView(view)
                .setPositiveButton(R.string.enviar, null)
                .setNegativeButton(R.string.cancelar, null)
                .create();

        dialog.setOnShowListener(d -> {
            Button btnEnviar = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            btnEnviar.setOnClickListener(v -> {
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

                btnEnviar.setEnabled(false);
                String carritoId = carritos.get(pos).getId();
                String nombreCarritoDoc = carritos.get(pos).getString("nombre");
                String nombreCarrito = nombreCarritoDoc != null ? nombreCarritoDoc : carritoId;

                enviar(dialog, btnEnviar, sku, carritoId, nombreCarrito, cantidad, null);
            });
        });

        return dialog;
    }

    /** decision null: primer intento; si el carrito tiene otro precio, se pregunta y se reintenta. */
    private void enviar(AlertDialog dialog, Button btnEnviar, String sku, String carritoId,
                        String nombreCarrito, long cantidad, @Nullable PreciosEnvio.Decision decision) {
        repository.transferirStockACarrito(sku, carritoId, cantidad, decision,
                new InventarioRepository.EnvioCallback() {
                    @Override public void onExito() {
                        if (!isAdded()) return;
                        Toast.makeText(getContext(),
                                getString(R.string.enviado_a_carrito, cantidad, nombreCarrito),
                                Toast.LENGTH_LONG).show();
                        dialog.dismiss();
                    }
                    @Override public void onPrecioDistinto(double precioCarrito, double precioInventario) {
                        if (!isAdded()) return;
                        PreguntaPrecioEnvio.mostrar(requireContext(), precioCarrito, precioInventario,
                                nuevaDecision -> enviar(dialog, btnEnviar, sku, carritoId, nombreCarrito, cantidad, nuevaDecision),
                                () -> btnEnviar.setEnabled(true));
                    }
                    @Override public void onError(String mensaje) {
                        if (!isAdded()) return;
                        btnEnviar.setEnabled(true);
                        Toast.makeText(getContext(), mensaje, Toast.LENGTH_LONG).show();
                    }
                });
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
                            spinner.setAdapter(new ArrayAdapter<>(requireContext(),
                                    android.R.layout.simple_spinner_dropdown_item, nombres));
                        }
                    });
        }
    }

    private long parseLongSeguro(String t) {
        try { return Long.parseLong(t); } catch (NumberFormatException e) { return 0; }
    }
}