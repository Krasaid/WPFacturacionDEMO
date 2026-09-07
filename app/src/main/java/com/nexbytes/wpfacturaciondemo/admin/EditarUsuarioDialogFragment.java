package com.nexbytes.wpfacturaciondemo.admin;

import android.app.Dialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.nexbytes.wpfacturaciondemo.R;

import java.util.ArrayList;
import java.util.List;

public class EditarUsuarioDialogFragment extends DialogFragment {

    private static final String ARG_UID = "uid";
    private static final String ARG_NOMBRE = "nombre";
    private static final String ARG_IDENTIFICADOR = "identificador";
    private static final String ARG_ROL = "rol";
    private static final String ARG_CARRITO = "carrito";

    private final GestionUsuariosRepository repository = new GestionUsuariosRepository();
    private final List<DocumentSnapshot> carritos = new ArrayList<>();
    private String carritoAnteriorId;

    public static EditarUsuarioDialogFragment newInstance(Usuario usuario) {
        EditarUsuarioDialogFragment f = new EditarUsuarioDialogFragment();
        Bundle args = new Bundle();
        args.putString(ARG_UID, usuario.getUid());
        args.putString(ARG_NOMBRE, usuario.getNombre());
        args.putString(ARG_IDENTIFICADOR, usuario.getIdentificador());
        args.putString(ARG_ROL, usuario.getRol());
        args.putString(ARG_CARRITO, usuario.getCarritoActivoId());
        f.setArguments(args);
        return f;
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(Bundle savedInstanceState) {
        View view = LayoutInflater.from(getContext()).inflate(R.layout.dialog_editar_usuario, null);

        String uid = getArguments() != null ? getArguments().getString(ARG_UID) : "";
        String rol = getArguments() != null ? getArguments().getString(ARG_ROL) : "";
        carritoAnteriorId = getArguments() != null ? getArguments().getString(ARG_CARRITO) : null;
        boolean esVendedor = "VENDEDOR".equals(rol);

        EditText editNombre = view.findViewById(R.id.edit_nombre_editar);
        EditText editIdentificador = view.findViewById(R.id.edit_identificador_editar);
        Spinner spinnerCarrito = view.findViewById(R.id.spinner_carrito_editar);
        View contenedorCarrito = view.findViewById(R.id.contenedor_carrito_editar);

        if (getArguments() != null) {
            editNombre.setText(getArguments().getString(ARG_NOMBRE));
            editIdentificador.setText(getArguments().getString(ARG_IDENTIFICADOR));
        }
        editIdentificador.setEnabled(false);

        contenedorCarrito.setVisibility(esVendedor ? View.VISIBLE : View.GONE);
        if (esVendedor) cargarCarritos(spinnerCarrito, uid);

        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setTitle(R.string.editar_usuario)
                .setView(view)
                .setPositiveButton(R.string.guardar, null)
                .setNegativeButton(R.string.cancelar, null)
                .create();

        dialog.setOnShowListener(d -> {
            Button btnGuardar = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            btnGuardar.setOnClickListener(v ->
                    guardar(uid, editNombre, spinnerCarrito, esVendedor, btnGuardar, dialog));
        });

        return dialog;
    }

    private void guardar(String uid, EditText editNombre, Spinner spinnerCarrito,
                          boolean esVendedor, Button btnGuardar, AlertDialog dialog) {

        String nombre = editNombre.getText().toString().trim();
        if (nombre.isEmpty()) {
            editNombre.setError(getString(R.string.campo_requerido));
            return;
        }

        String carritoNuevoId = null;
        if (esVendedor) {
            int pos = spinnerCarrito.getSelectedItemPosition();
            if (pos >= 0 && pos < carritos.size()) {
                carritoNuevoId = carritos.get(pos).getId();
            }
        }

        btnGuardar.setEnabled(false);

        repository.editarUsuario(uid, nombre, carritoNuevoId, carritoAnteriorId,
                new GestionUsuariosRepository.SimpleCallback() {
                    @Override
                    public void onExito() {
                        if (!isAdded()) return;
                        Toast.makeText(getContext(), R.string.usuario_actualizado, Toast.LENGTH_SHORT).show();
                        dialog.dismiss();
                    }

                    @Override
                    public void onError(String mensaje) {
                        if (!isAdded()) return;
                        btnGuardar.setEnabled(true);
                        Toast.makeText(getContext(), mensaje, Toast.LENGTH_LONG).show();
                    }
                });
    }

    private void cargarCarritos(Spinner spinner, String uidActual) {
        FirebaseFirestore.getInstance().collection("carritos").get()
                .addOnSuccessListener(snapshot -> {
                    if (!isAdded() || snapshot == null) return;

                    carritos.clear();
                    carritos.addAll(snapshot.getDocuments());

                    List<String> nombres = new ArrayList<>();
                    int posicionActual = 0;

                    for (int i = 0; i < carritos.size(); i++) {
                        DocumentSnapshot doc = carritos.get(i);
                        String nombre = doc.getString("nombre");
                        String asignado = doc.getString("vendedor_asignado_id");

                        if (asignado != null && !asignado.isEmpty() && !asignado.equals(uidActual)) {
                            nombres.add((nombre != null ? nombre : doc.getId()) + " (ocupado)");
                        } else {
                            nombres.add(nombre != null ? nombre : doc.getId());
                        }

                        if (doc.getId().equals(carritoAnteriorId)) posicionActual = i;
                    }

                    spinner.setAdapter(new ArrayAdapter<>(requireContext(),
                            android.R.layout.simple_spinner_dropdown_item, nombres));
                    spinner.setSelection(posicionActual);
                });
    }
}