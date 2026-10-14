package com.nexbytes.wpfacturaciondemo.admin;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.util.ErroresFirestore;
import com.nexbytes.wpfacturaciondemo.util.EstadoListaHelper;

import java.util.ArrayList;
import java.util.List;

public class CarritosFragment extends Fragment implements CarritoAdapter.OnCarritoAccionListener {

    private ListenerRegistration listener;
    private CarritoAdapter adapter;
    private EstadoListaHelper estado;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_carritos, container, false);

        RecyclerView recycler = view.findViewById(R.id.recycler_carritos);
        recycler.setLayoutManager(new LinearLayoutManager(getContext()));
        adapter = new CarritoAdapter(new ArrayList<>(), this);
        recycler.setAdapter(adapter);

        estado = new EstadoListaHelper(view, recycler);

        view.findViewById(R.id.fab_agregar_carrito).setOnClickListener(v ->
                new CrearCarritoDialogFragment().show(getChildFragmentManager(), "crear_carrito"));

        return view;
    }

    @Override
    public void onStart() {
        super.onStart();
        estado.mostrarCargando();

        listener = FirebaseFirestore.getInstance().collection("carritos")
                .addSnapshotListener((snapshot, error) -> {
                    if (!isAdded()) return;

                    if (error != null) {
                        estado.mostrarError(ErroresFirestore.traducir(requireContext(), error), () -> {});
                        return;
                    }

                    if (snapshot == null) return;

                    List<DocumentSnapshot> carritos = snapshot.getDocuments();
                    carritos.sort((a, b) -> {
                        String na = a.getString("nombre");
                        String nb = b.getString("nombre");
                        if (na == null) na = a.getId();
                        if (nb == null) nb = b.getId();
                        return na.compareToIgnoreCase(nb);
                    });

                    adapter.actualizar(carritos);

                    if (carritos.isEmpty()) {
                        estado.mostrarVacio(R.string.sin_carritos, R.drawable.ic_carrito);
                    } else {
                        estado.mostrarContenido();
                    }
                });
    }

    @Override
    public void onStop() {
        super.onStop();
        if (listener != null) listener.remove();
    }

    @Override
    public void onCarritoClick(DocumentSnapshot carritoDoc) {
        if (getActivity() == null) return;
        DetalleCarritoFragment fragment = DetalleCarritoFragment.newInstance(
                carritoDoc.getId(), carritoDoc.getString("nombre"));
        getActivity().getSupportFragmentManager().beginTransaction()
                .replace(R.id.contenedor_fragment, fragment)
                .addToBackStack(null)
                .commit();
    }

    @Override
    public void onEditarCarrito(DocumentSnapshot carrito) {
        EditarCarritoDialogFragment.newInstance(
                carrito.getId(),
                carrito.getString("nombre"),
                carrito.getString("estado")
        ).show(getChildFragmentManager(), "editar_carrito");
    }
}