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
        carritoAnteriorId = getArguments() != null ? getArguments().getString(ARG_CARRITO) : null;

        EditText editNombre = view.findViewById(R.id.edit_nombre_editar);
        EditText editIdentificador = view.findViewById(R.id.edit_identificador_editar);
        Spinner spinnerCarrito = view.findViewById(R.id.spinner_carrito_editar);
        View contenedorCarrito = view.findViewById(R.id.contenedor_carrito_editar);

        if (getArguments() != null) {
            editNombre.setText(getArguments().getString(ARG_NOMBRE));
            editIdentificador.setText(getArguments().getString(ARG_IDENTIFICADOR));
        }
        editIdentificador.setEnabled(false);

        contenedorCarrito.setVisibility(View.VISIBLE);
        cargarCarritos(spinnerCarrito, uid);

        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setTitle(R.string.editar_usuario)
                .setView(view)
                .setPositiveButton(R.string.guardar, null)
                .setNegativeButton(R.string.cancelar, null)
                .create();

        dialog.setOnShowListener(d -> {
            Button btnGuardar = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            btnGuardar.setOnClickListener(v ->
                    guardar(uid, editNombre, spinnerCarrito, btnGuardar, dialog));
        });

        return dialog;
    }

    private void guardar(String uid, EditText editNombre, Spinner spinnerCarrito,
                         Button btnGuardar, AlertDialog dialog) {

        String nombre = editNombre.getText().toString().trim();
        if (nombre.isEmpty()) {
            editNombre.setError(getString(R.string.campo_requerido));
            return;
        }

        String carritoNuevoId = null;
        int pos = spinnerCarrito.getSelectedItemPosition();
        if (pos > 0 && pos <= carritos.size()) {
            carritoNuevoId = carritos.get(pos - 1).getId();
        }

        boolean cambiaCarrito = carritoAnteriorId != null
                && !carritoAnteriorId.equals(carritoNuevoId);

        if (cambiaCarrito) {
            confirmarCambioCarrito(uid, nombre, carritoNuevoId, btnGuardar, dialog);
        } else {
            ejecutarGuardado(uid, nombre, carritoNuevoId, btnGuardar, dialog);
        }
    }

    private void confirmarCambioCarrito(String uid, String nombre, String carritoNuevoId,
                                         Button btnGuardar, AlertDialog dialog) {
        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.cambio_carrito_titulo)
                .setMessage(R.string.aviso_cambio_carrito)
                .setPositiveButton(R.string.confirmar, (d, w) ->
                        ejecutarGuardado(uid, nombre, carritoNuevoId, btnGuardar, dialog))
                .setNegativeButton(R.string.cancelar, null)
                .show();
    }

    private void ejecutarGuardado(String uid, String nombre, String carritoNuevoId,
                                  Button btnGuardar, AlertDialog dialog) {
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
        FirebaseFirestore.getInstance().collection("carritos")
                .whereEqualTo("estado", "OPERATIVO")
                .get()
                .addOnSuccessListener(snapshot -> {
                    if (!isAdded() || snapshot == null) return;

                    carritos.clear();
                    carritos.addAll(snapshot.getDocuments());

                    List<String> nombres = new ArrayList<>();
                    nombres.add(getString(R.string.sin_carrito)); // Posición 0

                    int posicionActual = 0;

                    for (int i = 0; i < carritos.size(); i++) {
                        DocumentSnapshot doc = carritos.get(i);
                        String nombre = doc.getString("nombre");
                        if (nombre == null) nombre = doc.getId();

                        List<String> asignados = obtenerVendedoresAsignados(doc);
                        int cantidad = asignados.size();

                        // No contar al usuario que estamos editando
                        if (asignados.contains(uidActual)) {
                            cantidad--;
                        }

                        if (cantidad <= 0) {
                            nombres.add(nombre);
                        } else {
                            nombres.add(nombre + " (" + cantidad + " vendedor"
                                    + (cantidad > 1 ? "es" : "") + ")");
                        }

                        if (doc.getId().equals(carritoAnteriorId)) {
                            posicionActual = i + 1; // +1 porque "Sin carrito" está en 0
                        }
                    }

                    spinner.setAdapter(new ArrayAdapter<>(requireContext(),
                            android.R.layout.simple_spinner_dropdown_item, nombres));
                    spinner.setSelection(posicionActual);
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