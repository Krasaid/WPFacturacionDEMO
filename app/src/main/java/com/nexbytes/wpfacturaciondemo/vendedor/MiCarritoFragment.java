package com.nexbytes.wpfacturaciondemo.vendedor;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.SessionManager;
import com.nexbytes.wpfacturaciondemo.inventario.ItemStockCarrito;
import com.nexbytes.wpfacturaciondemo.util.ErroresFirestore;
import com.nexbytes.wpfacturaciondemo.util.EstadoListaHelper;

import java.text.Collator;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MiCarritoFragment extends Fragment {

    private ListenerRegistration listener;
    private StockConsultaAdapter adapter;
    private EstadoListaHelper estado;
    private TextView txtResumen;

    private List<ItemStockCarrito> stockCompleto = new ArrayList<>();
    private String textoBusqueda = "";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_mi_carrito, container, false);

        RecyclerView recycler = view.findViewById(R.id.recycler_mi_carrito);
        recycler.setLayoutManager(new LinearLayoutManager(getContext()));
        adapter = new StockConsultaAdapter(new ArrayList<>());
        recycler.setAdapter(adapter);

        estado = new EstadoListaHelper(view, recycler);
        txtResumen = view.findViewById(R.id.txt_resumen_carrito);

        EditText editBuscar = view.findViewById(R.id.edit_buscar_stock);
        editBuscar.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                textoBusqueda = s.toString();
                aplicarFiltro();
            }
        });

        return view;
    }

    @Override
    public void onStart() {
        super.onStart();

        String carritoId = SessionManager.getInstance().getCarritoActivoId();
        if (carritoId == null) {
            estado.mostrarVacio(R.string.sin_carrito_asignado, R.drawable.ic_carrito);
            return;
        }

        estado.mostrarCargando();

        listener = FirebaseFirestore.getInstance()
            .collection("carritos").document(carritoId).collection("stock")
            .addSnapshotListener((snapshot, error) -> {
                if (!isAdded()) return;

                if (error != null || snapshot == null) {
                    if (error != null) {
                        estado.mostrarError(ErroresFirestore.traducir(requireContext(), error), () -> {});
                    }
                    return;
                }

                List<ItemStockCarrito> items = new ArrayList<>();
                for (DocumentSnapshot doc : snapshot.getDocuments()) {
                    items.add(ItemStockCarrito.desde(doc));
                }

                // Agotados al final; el resto alfabético respetando acentos del español
                Collator collator = Collator.getInstance(Locale.forLanguageTag("es-SV"));
                collator.setStrength(Collator.PRIMARY);
                items.sort((a, b) -> {
                    boolean aVacio = a.getCantidadDisponible() <= 0;
                    boolean bVacio = b.getCantidadDisponible() <= 0;
                    if (aVacio != bVacio) return aVacio ? 1 : -1;
                    return collator.compare(
                            a.getNombreProducto() != null ? a.getNombreProducto() : "",
                            b.getNombreProducto() != null ? b.getNombreProducto() : "");
                });

                stockCompleto = items;
                aplicarFiltro();
            });
    }

    private void aplicarFiltro() {
        String query = normalizar(textoBusqueda);
        List<ItemStockCarrito> filtrados = new ArrayList<>();

        for (ItemStockCarrito item : stockCompleto) {
            if (query.isEmpty()
                    || normalizar(item.getNombreProducto()).contains(query)
                    || normalizar(item.getSku()).contains(query)) {
                filtrados.add(item);
            }
        }

        adapter.actualizar(filtrados);
        actualizarResumen();

        if (stockCompleto.isEmpty()) {
            estado.mostrarVacio(R.string.carrito_sin_stock, R.drawable.ic_inventario);
        } else if (filtrados.isEmpty()) {
            estado.mostrarVacio(R.string.sin_resultados_busqueda, R.drawable.ic_search);
        } else {
            estado.mostrarContenido();
        }
    }

    private void actualizarResumen() {
        long unidades = 0;
        int agotados = 0;
        for (ItemStockCarrito item : stockCompleto) {
            unidades += item.getCantidadDisponible();
            if (item.getCantidadDisponible() <= 0) agotados++;
        }

        String texto = getString(R.string.resumen_carrito, stockCompleto.size(), unidades);
        if (agotados > 0) {
            texto += getString(R.string.sufijo_agotados, agotados);
        }
        txtResumen.setText(texto);
    }

    /** Ignora acentos y mayúsculas: "audifonos" encuentra "Audífonos". */
    private String normalizar(String texto) {
        if (texto == null) return "";
        String sinAcentos = Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        return sinAcentos.toLowerCase(Locale.forLanguageTag("es-SV")).trim();
    }

    @Override
    public void onStop() {
        super.onStop();
        if (listener != null) listener.remove();
    }
}
