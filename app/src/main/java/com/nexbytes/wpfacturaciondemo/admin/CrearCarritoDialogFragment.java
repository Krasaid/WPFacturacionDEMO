package com.nexbytes.wpfacturaciondemo.admin;

import android.app.Dialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;

import com.nexbytes.wpfacturaciondemo.R;

public class CrearCarritoDialogFragment extends DialogFragment {

    private final CarritosRepository repository = new CarritosRepository();

    @NonNull
    @Override
    public Dialog onCreateDialog(Bundle savedInstanceState) {
        View view = LayoutInflater.from(getContext())
                .inflate(R.layout.dialog_crear_carrito, null);

        EditText editNombre = view.findViewById(R.id.edit_nombre_carrito_nuevo);

        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setTitle(R.string.nuevo_carrito)
                .setView(view)
                .setPositiveButton(R.string.crear, null)
                .setNegativeButton(R.string.cancelar, null)
                .create();

        if (dialog.getWindow() != null) {
            dialog.getWindow().setSoftInputMode(
                    WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        }

        dialog.setOnShowListener(d -> {
            Button btnCrear = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            btnCrear.setOnClickListener(v -> {
                String nombre = editNombre.getText().toString().trim();

                if (nombre.isEmpty()) {
                    editNombre.setError(getString(R.string.campo_requerido));
                    return;
                }

                btnCrear.setEnabled(false);

                repository.crearCarrito(nombre, new CarritosRepository.SimpleCallback() {
                    @Override
                    public void onExito() {
                        if (!isAdded()) return;
                        Toast.makeText(getContext(),
                                getString(R.string.carrito_creado, nombre),
                                Toast.LENGTH_SHORT).show();
                        dialog.dismiss();
                    }

                    @Override
                    public void onError(String mensaje) {
                        if (!isAdded()) return;
                        btnCrear.setEnabled(true);
                        Toast.makeText(getContext(), mensaje, Toast.LENGTH_LONG).show();
                    }
                });
            });
        });

        return dialog;
    }
}