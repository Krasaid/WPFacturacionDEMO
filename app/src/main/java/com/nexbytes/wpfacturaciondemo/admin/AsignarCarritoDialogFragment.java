package com.nexbytes.wpfacturaciondemo.admin;

import android.app.Dialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.nexbytes.wpfacturaciondemo.R;

import java.util.ArrayList;
import java.util.List;

public class AsignarCarritoDialogFragment extends DialogFragment {

    private static final String ARG_UID = "uid";
    private static final String ARG_CARRITO_ACTUAL = "carrito_actual";

    private final GestionUsuariosRepository repository = new GestionUsuariosRepository();
    private final List<DocumentSnapshot> carritos = new ArrayList<>();
    private String uid;
    private String carritoActualId;

    public static AsignarCarritoDialogFragment newInstance(String uid, @Nullable String carritoActualId) {
        AsignarCarritoDialogFragment f = new AsignarCarritoDialogFragment();
        Bundle args = new Bundle();
        args.putString(ARG_UID, uid);
        args.putString(ARG_CARRITO_ACTUAL, carritoActualId);
        f.setArguments(args);
        return f;
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(Bundle savedInstanceState) {
        View view = LayoutInflater.from(getContext()).inflate(R.layout.dialog_asignar_carrito, null);
        Spinner spinner = view.findViewById(R.id.spinner_asignar_carrito);

        uid = getArguments() != null ? getArguments().getString(ARG_UID) : "";
        carritoActualId = getArguments() != null ? getArguments().getString(ARG_CARRITO_ACTUAL) : null;

        cargarCarritos(spinner);

        return new AlertDialog.Builder(requireContext())
                .setTitle(R.string.asignar_carrito)
                .setView(view)
                .setPositiveButton(R.string.guardar, (d, w) -> {
                    int pos = spinner.getSelectedItemPosition();
                    String nuevoId = null;
                    if (pos > 0 && pos <= carritos.size()) {
                        nuevoId = carritos.get(pos - 1).getId();
                    }
                    
                    repository.reasignarCarrito(uid, nuevoId, carritoActualId, new GestionUsuariosRepository.SimpleCallback() {
                        @Override public void onExito() {
                            if (isAdded()) Toast.makeText(getContext(), R.string.guardado, Toast.LENGTH_SHORT).show();
                        }
                        @Override public void onError(String mensaje) {
                            if (isAdded()) Toast.makeText(getContext(), mensaje, Toast.LENGTH_SHORT).show();
                        }
                    });
                })
                .setNegativeButton(R.string.cancelar, null)
                .create();
    }

    private void cargarCarritos(Spinner spinner) {
        FirebaseFirestore.getInstance().collection("carritos").get()
                .addOnSuccessListener(snapshot -> {
                    if (!isAdded() || snapshot == null) return;
                    carritos.clear();
                    carritos.addAll(snapshot.getDocuments());

                    List<String> nombres = new ArrayList<>();
                    nombres.add(getString(R.string.sin_carrito)); // Posición 0
                    
                    int seleccionPos = 0;

                    for (int i = 0; i < carritos.size(); i++) {
                        DocumentSnapshot doc = carritos.get(i);
                        String nombre = doc.getString("nombre");
                        
                        if (doc.getId().equals(carritoActualId)) {
                            seleccionPos = i + 1; // +1 porque "Sin carrito" está en 0
                            nombres.add((nombre != null ? nombre : doc.getId()) + " (actual)");
                        } else {
                            String asignado = doc.getString("vendedor_asignado_id");
                            nombres.add(asignado != null && !asignado.isEmpty()
                                    ? (nombre != null ? nombre : doc.getId()) + " (ocupado)"
                                    : (nombre != null ? nombre : doc.getId()));
                        }
                    }

                    spinner.setAdapter(new ArrayAdapter<>(requireContext(),
                            android.R.layout.simple_spinner_dropdown_item, nombres));
                    spinner.setSelection(seleccionPos);
                });
    }
}