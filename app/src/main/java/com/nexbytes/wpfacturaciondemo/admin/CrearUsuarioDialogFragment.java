package com.nexbytes.wpfacturaciondemo.admin;

import android.app.Dialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.RadioGroup;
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
import java.util.Locale;

public class CrearUsuarioDialogFragment extends DialogFragment {

    private final GestionUsuariosRepository repository = new GestionUsuariosRepository();
    private final List<DocumentSnapshot> carritos = new ArrayList<>();

    @NonNull
    @Override
    public Dialog onCreateDialog(Bundle savedInstanceState) {
        View view = LayoutInflater.from(getContext()).inflate(R.layout.dialog_crear_usuario, null);

        EditText editNombre = view.findViewById(R.id.edit_nombre_usuario);
        EditText editIdentificador = view.findViewById(R.id.edit_identificador_usuario);
        RadioGroup radioRol = view.findViewById(R.id.radio_rol);
        Spinner spinnerCarrito = view.findViewById(R.id.spinner_carrito_usuario);
        View contenedorCarrito = view.findViewById(R.id.contenedor_carrito);

        radioRol.setOnCheckedChangeListener((group, checkedId) ->
                contenedorCarrito.setVisibility(
                        checkedId == R.id.radio_vendedor ? View.VISIBLE : View.GONE));

        cargarCarritos(spinnerCarrito);

        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setTitle(R.string.nuevo_usuario)
                .setView(view)
                .setPositiveButton(R.string.crear, null)
                .setNegativeButton(R.string.cancelar, null)
                .create();

        dialog.setOnShowListener(d -> {
            Button btnCrear = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            btnCrear.setOnClickListener(v -> validarYCrear(
                    editNombre, editIdentificador, radioRol, spinnerCarrito, btnCrear, dialog));
        });

        return dialog;
    }

    private void validarYCrear(EditText editNombre, EditText editId, RadioGroup radioRol,
                                Spinner spinnerCarrito, Button btnCrear, AlertDialog dialog) {

        String nombre = editNombre.getText().toString().trim();
        String identificador = editId.getText().toString().trim().toLowerCase(Locale.ROOT);
        boolean esVendedor = radioRol.getCheckedRadioButtonId() == R.id.radio_vendedor;

        if (nombre.isEmpty()) { editNombre.setError(getString(R.string.campo_requerido)); return; }

        if (identificador.isEmpty()) { editId.setError(getString(R.string.campo_requerido)); return; }
        if (!identificador.matches("[a-z0-9._-]+")) {
            editId.setError(getString(R.string.identificador_invalido));
            return;
        }

        String carritoId = null;
        if (esVendedor) {
            int pos = spinnerCarrito.getSelectedItemPosition();
            if (pos < 0 || pos >= carritos.size()) {
                Toast.makeText(getContext(), R.string.selecciona_carrito, Toast.LENGTH_SHORT).show();
                return;
            }
            carritoId = carritos.get(pos).getId();
        }

        btnCrear.setEnabled(false);

        repository.crearUsuario(requireContext(), identificador, nombre,
                esVendedor ? "VENDEDOR" : "ADMIN", carritoId,
                new GestionUsuariosRepository.UsuarioCallback() {
                    @Override
                    public void onExito(String uid) {
                        if (!isAdded()) return;
                        Toast.makeText(getContext(),
                                getString(R.string.usuario_creado_con_pin, nombre), Toast.LENGTH_LONG).show();
                        dialog.dismiss();
                    }

                    @Override
                    public void onError(String mensaje) {
                        if (!isAdded()) return;
                        btnCrear.setEnabled(true);
                        Toast.makeText(getContext(), mensaje, Toast.LENGTH_LONG).show();
                    }
                });
    }

    private void cargarCarritos(Spinner spinner) {
        FirebaseFirestore.getInstance().collection("carritos")
                .whereEqualTo("estado", "OPERATIVO")
                .get()
                .addOnSuccessListener(snapshot -> {
                    if (!isAdded() || snapshot == null) return;
                    carritos.clear();
                    carritos.addAll(snapshot.getDocuments());

                    List<String> nombres = new ArrayList<>();
                    for (DocumentSnapshot doc : carritos) {
                        String nombre = doc.getString("nombre");
                        if (nombre == null) nombre = doc.getId();

                        List<String> asignados = obtenerVendedoresAsignados(doc);
                        int cantidad = asignados.size();

                        if (cantidad <= 0) {
                            nombres.add(nombre);
                        } else {
                            nombres.add(nombre + " (" + cantidad + " vendedor"
                                    + (cantidad > 1 ? "es" : "") + ")");
                        }
                    }
                    spinner.setAdapter(new ArrayAdapter<>(requireContext(),
                            android.R.layout.simple_spinner_dropdown_item, nombres));
                });
    }

    private List<String> obtenerVendedoresAsignados(DocumentSnapshot doc) {
        List<String> asignados = new ArrayList<>();
        Object campo = doc.get("vendedores_asignados");

        if (campo instanceof List) {
            for (Object o : (List<?>) campo) {
                if (o instanceof String) {
                    String s = ((String) o).trim();
                    if (!s.isEmpty() && !"null".equals(s)) {
                        asignados.add(s);
                    }
                }
            }
        } else if (campo instanceof String) {
            String uid = ((String) campo).trim();
            if (!uid.isEmpty() && !"null".equals(uid)) {
                asignados.add(uid);
            }
        } else {
            String viejoUid = doc.getString("vendedor_asignado_id");
            if (viejoUid != null) {
                String uid = viejoUid.trim();
                if (!uid.isEmpty() && !"null".equals(uid)) {
                    asignados.add(uid);
                }
            }
        }
        return asignados;
    }
}