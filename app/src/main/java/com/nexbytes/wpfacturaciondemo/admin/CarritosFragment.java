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
import com.nexbytes.wpfacturaciondemo.R;

import java.util.ArrayList;
import java.util.List;

public class CarritosFragment extends Fragment {

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_carritos, container, false);
        RecyclerView recyclerView = view.findViewById(R.id.recycler_carritos);
        recyclerView.setLayoutManager(new LinearLayoutManager(getContext()));

        CarritoAdapter adapter = new CarritoAdapter(new ArrayList<>(), this::abrirDetalle);
        recyclerView.setAdapter(adapter);

        FirebaseFirestore.getInstance().collection("carritos").get()
                .addOnSuccessListener(snapshot -> {
                    if (!isAdded()) return;
                    List<DocumentSnapshot> docs = snapshot.getDocuments();
                    adapter.actualizar(docs);
                });

        return view;
    }

    private void abrirDetalle(DocumentSnapshot carritoDoc) {
        if (getActivity() == null) return;
        DetalleCarritoFragment fragment = DetalleCarritoFragment.newInstance(
                carritoDoc.getId(), carritoDoc.getString("nombre"));
        getActivity().getSupportFragmentManager().beginTransaction()
                .replace(R.id.contenedor_fragment, fragment)
                .addToBackStack(null)
                .commit();
    }
}