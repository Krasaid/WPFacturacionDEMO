package com.nexbytes.wpfacturaciondemo.admin;

import android.app.Dialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.inventario.MovimientoStock;
import com.nexbytes.wpfacturaciondemo.inventario.MovimientosRepository;
import com.nexbytes.wpfacturaciondemo.util.ErroresFirestore;
import com.nexbytes.wpfacturaciondemo.util.EstadoListaHelper;

import java.util.List;
import com.nexbytes.wpfacturaciondemo.util.CodigoProducto;

/**
 * Movimientos de stock de un carrito, del más reciente al más antiguo: de un producto o de todo
 * el carrito (este último incluye productos ya retirados, que no aparecen en la lista de stock).
 */
public class HistorialMovimientosDialogFragment extends DialogFragment {

    private static final String ARG_CARRITO_ID = "carrito_id";
    private static final String ARG_SKU = "sku";
    private static final String ARG_NOMBRE = "nombre";

    private final MovimientosRepository repository = new MovimientosRepository();

    /** Todos los productos del carrito. */
    public static HistorialMovimientosDialogFragment delCarrito(String carritoId, @Nullable String nombreCarrito) {
        return crear(carritoId, null, nombreCarrito);
    }

    public static HistorialMovimientosDialogFragment delProducto(String carritoId, String sku, String nombreProducto) {
        return crear(carritoId, sku, nombreProducto);
    }

    private static HistorialMovimientosDialogFragment crear(String carritoId, @Nullable String sku, @Nullable String nombre) {
        HistorialMovimientosDialogFragment f = new HistorialMovimientosDialogFragment();
        Bundle args = new Bundle();
        args.putString(ARG_CARRITO_ID, carritoId);
        args.putString(ARG_SKU, sku);
        args.putString(ARG_NOMBRE, nombre);
        f.setArguments(args);
        return f;
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        Bundle args = requireArguments();
        String carritoId = args.getString(ARG_CARRITO_ID);
        String sku = args.getString(ARG_SKU);
        String nombre = args.getString(ARG_NOMBRE);

        View view = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_historial_movimientos, null);
        RecyclerView recycler = view.findViewById(R.id.recycler_movimientos);
        recycler.setLayoutManager(new LinearLayoutManager(requireContext()));
        boolean todoElCarrito = sku == null;
        MovimientoAdapter adapter = new MovimientoAdapter(todoElCarrito);
        recycler.setAdapter(adapter);
        EstadoListaHelper estado = new EstadoListaHelper(view, recycler);

        cargar(carritoId, sku, adapter, estado);

        String titulo = todoElCarrito
                ? getString(R.string.historial_carrito_titulo, nombre != null ? nombre : carritoId)
                : getString(R.string.historial_movimientos_titulo, CodigoProducto.plano(requireContext(), nombre, sku));

        return new AlertDialog.Builder(requireContext())
                .setTitle(titulo)
                .setView(view)
                .setPositiveButton(R.string.cerrar, null)
                .create();
    }

    private void cargar(String carritoId, @Nullable String sku, MovimientoAdapter adapter, EstadoListaHelper estado) {
        estado.mostrarCargando();
        MovimientosRepository.MovimientosCallback callback = new MovimientosRepository.MovimientosCallback() {
            @Override
            public void onExito(List<MovimientoStock> movimientos) {
                if (!isAdded()) return;
                adapter.actualizar(movimientos);
                if (movimientos.isEmpty()) {
                    estado.mostrarVacio(sku == null ? R.string.sin_movimientos_carrito : R.string.sin_movimientos,
                            R.drawable.ic_historial);
                } else {
                    estado.mostrarContenido();
                }
            }

            @Override
            public void onError(Exception e) {
                if (!isAdded()) return;
                estado.mostrarError(ErroresFirestore.traducir(requireContext(), e),
                        () -> cargar(carritoId, sku, adapter, estado));
            }
        };

        if (sku == null) {
            repository.consultarPorCarrito(carritoId, callback);
        } else {
            repository.consultarPorProducto(carritoId, sku, callback);
        }
    }
}
