package com.nexbytes.wpfacturaciondemo.admin;

import android.app.Dialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;

import com.google.android.material.switchmaterial.SwitchMaterial;
import com.google.firebase.firestore.FirebaseFirestore;
import com.nexbytes.wpfacturaciondemo.R;

import java.util.HashMap;
import java.util.Map;

public class EditarCarritoDialogFragment extends DialogFragment {

    private static final String ARG_ID = "carrito_id";
    private static final String ARG_NOMBRE = "nombre";
    private static final String ARG_ESTADO = "estado";

    public static EditarCarritoDialogFragment newInstance(String id, String nombre, String estado) {
        EditarCarritoDialogFragment f = new EditarCarritoDialogFragment();
        Bundle args = new Bundle();
        args.putString(ARG_ID, id);
        args.putString(ARG_NOMBRE, nombre);
        args.putString(ARG_ESTADO, estado);
        f.setArguments(args);
        return f;
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(Bundle savedInstanceState) {
        View view = LayoutInflater.from(getContext()).inflate(R.layout.dialog_editar_carrito, null);

        String carritoId = getArguments() != null ? getArguments().getString(ARG_ID) : "";
        EditText editNombre = view.findViewById(R.id.edit_nombre_carrito);
        SwitchMaterial switchOperativo = view.findViewById(R.id.switch_operativo);
        TextView txtId = view.findViewById(R.id.txt_id_carrito);

        if (getArguments() != null) {
            editNombre.setText(getArguments().getString(ARG_NOMBRE));
            switchOperativo.setChecked("OPERATIVO".equals(getArguments().getString(ARG_ESTADO)));
        }
        txtId.setText(getString(R.string.formato_id_carrito, carritoId));

        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setTitle(R.string.editar_carrito)
                .setView(view)
                .setPositiveButton(R.string.guardar, null)
                .setNegativeButton(R.string.cancelar, null)
                .create();

        dialog.setOnShowListener(d -> {
            Button btn = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            btn.setOnClickListener(v -> {
                String nombre = editNombre.getText().toString().trim();
                if (nombre.isEmpty()) {
                    editNombre.setError(getString(R.string.campo_requerido));
                    return;
                }

                btn.setEnabled(false);
                Map<String, Object> cambios = new HashMap<>();
                cambios.put("nombre", nombre);
                cambios.put("estado", switchOperativo.isChecked() ? "OPERATIVO" : "INACTIVO");

                FirebaseFirestore.getInstance().collection("carritos").document(carritoId)
                        .update(cambios)
                        .addOnSuccessListener(x -> {
                            if (isAdded()) {
                                Toast.makeText(getContext(), R.string.carrito_actualizado, Toast.LENGTH_SHORT).show();
                                dialog.dismiss();
                            }
                        })
                        .addOnFailureListener(e -> {
                            if (isAdded()) {
                                btn.setEnabled(true);
                                Toast.makeText(getContext(), e.getMessage(), Toast.LENGTH_LONG).show();
                            }
                        });
            });
        });

        return dialog;
    }
}