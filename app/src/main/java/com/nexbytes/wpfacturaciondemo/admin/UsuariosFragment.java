package com.nexbytes.wpfacturaciondemo.admin;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.firestore.ListenerRegistration;
import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.SessionManager;
import com.nexbytes.wpfacturaciondemo.util.ErroresFirestore;
import com.nexbytes.wpfacturaciondemo.util.EstadoListaHelper;

import java.util.ArrayList;
import java.util.List;

public class UsuariosFragment extends Fragment implements UsuarioAdapter.OnUsuarioAccionListener {

    private final GestionUsuariosRepository repository = new GestionUsuariosRepository();
    private ListenerRegistration listener;
    private UsuarioAdapter adapter;
    private EstadoListaHelper estado;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_usuarios, container, false);

        RecyclerView recycler = view.findViewById(R.id.recycler_usuarios);
        recycler.setLayoutManager(new LinearLayoutManager(getContext()));
        adapter = new UsuarioAdapter(new ArrayList<>(), this);
        recycler.setAdapter(adapter);

        estado = new EstadoListaHelper(view, recycler);

        view.findViewById(R.id.fab_agregar_usuario).setOnClickListener(v ->
                new CrearUsuarioDialogFragment().show(getChildFragmentManager(), "crear_usuario"));

        return view;
    }

    @Override
    public void onStart() {
        super.onStart();
        estado.mostrarCargando();

        listener = repository.observarUsuarios(new GestionUsuariosRepository.UsuariosCallback() {
            @Override
            public void onCambio(List<Usuario> usuarios) {
                if (!isAdded()) return;

                usuarios.sort((a, b) -> {
                    if (a.isActivo() != b.isActivo()) return a.isActivo() ? -1 : 1;
                    String na = a.getNombre() != null ? a.getNombre() : "";
                    String nb = b.getNombre() != null ? b.getNombre() : "";
                    return na.compareToIgnoreCase(nb);
                });

                adapter.actualizar(usuarios);

                if (usuarios.isEmpty()) {
                    estado.mostrarVacio(R.string.sin_usuarios, R.drawable.ic_usuarios);
                } else {
                    estado.mostrarContenido();
                }
            }

            @Override
            public void onError(Exception e) {
                if (!isAdded()) return;
                estado.mostrarError(ErroresFirestore.traducir(requireContext(), e), () -> {});
            }
        });
    }

    @Override
    public void onStop() {
        super.onStop();
        if (listener != null) listener.remove();
    }

    @Override
    public void onEditarUsuario(Usuario usuario) {
        EditarUsuarioDialogFragment.newInstance(usuario)
                .show(getChildFragmentManager(), "editar_usuario");
    }

    @Override
    public void onCambiarEstado(Usuario usuario) {
        if (usuario.getUid() != null && usuario.getUid().equals(SessionManager.getInstance().getUid())) {
            Toast.makeText(getContext(), R.string.no_puedes_desactivarte, Toast.LENGTH_SHORT).show();
            return;
        }

        boolean activar = !usuario.isActivo();
        new AlertDialog.Builder(requireContext())
                .setTitle(activar ? R.string.activar_usuario : R.string.desactivar_usuario)
                .setMessage(getString(activar ? R.string.confirmar_activar : R.string.confirmar_desactivar,
                        usuario.getNombre() != null ? usuario.getNombre() : usuario.getIdentificador()))
                .setPositiveButton(R.string.confirmar, (d, w) ->
                        repository.cambiarEstado(usuario.getUid(), activar,
                                new GestionUsuariosRepository.SimpleCallback() {
                                    @Override public void onExito() { }
                                    @Override public void onError(String m) {
                                        if (isAdded()) Toast.makeText(getContext(), m, Toast.LENGTH_SHORT).show();
                                    }
                                }))
                .setNegativeButton(R.string.cancelar, null)
                .show();
    }
}