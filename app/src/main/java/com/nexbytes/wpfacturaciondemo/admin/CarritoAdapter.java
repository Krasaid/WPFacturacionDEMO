package com.nexbytes.wpfacturaciondemo.admin;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.PopupMenu;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.firestore.DocumentSnapshot;
import com.nexbytes.wpfacturaciondemo.R;

import java.util.ArrayList;
import java.util.List;

public class CarritoAdapter extends RecyclerView.Adapter<CarritoAdapter.ViewHolder> {

    public interface OnCarritoAccionListener {
        void onCarritoClick(DocumentSnapshot carritoDoc);
        void onEditarCarrito(DocumentSnapshot carritoDoc);
    }

    private List<DocumentSnapshot> carritos;
    private final OnCarritoAccionListener listener;

    public CarritoAdapter(List<DocumentSnapshot> carritos, OnCarritoAccionListener listener) {
        this.carritos = carritos;
        this.listener = listener;
    }

    public void actualizar(List<DocumentSnapshot> nuevos) {
        this.carritos = nuevos;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_carrito, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        DocumentSnapshot doc = carritos.get(position);
        Context ctx = holder.itemView.getContext();
        String nombre = doc.getString("nombre");
        holder.txtNombre.setText(nombre != null ? nombre : doc.getId());
        holder.txtId.setText(ctx.getString(R.string.formato_id_carrito, doc.getId()));

        List<String> asignados = obtenerVendedoresAsignados(doc);
        int cantidad = asignados.size();

        if (cantidad == 0) {
            holder.txtVendedores.setText(R.string.sin_vendedor_asignado);
            holder.txtVendedores.setTextColor(ContextCompat.getColor(ctx, R.color.naranja_advertencia));
        } else {
            holder.txtVendedores.setText(ctx.getResources().getQuantityString(
                    R.plurals.vendedores_asignados, cantidad, cantidad));
            holder.txtVendedores.setTextColor(ContextCompat.getColor(ctx, R.color.gris_secundario));
        }

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onCarritoClick(doc);
        });

        holder.itemView.setOnLongClickListener(v -> {
            PopupMenu menu = new PopupMenu(v.getContext(), v);
            menu.getMenu().add(0, 1, 0, R.string.editar_carrito);
            menu.setOnMenuItemClickListener(item -> {
                if (item.getItemId() == 1 && listener != null) {
                    listener.onEditarCarrito(doc);
                    return true;
                }
                return false;
            });
            menu.show();
            return true;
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

    @Override
    public int getItemCount() { return carritos.size(); }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView txtNombre, txtId, txtVendedores;
        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            txtNombre = itemView.findViewById(R.id.txt_nombre_carrito_item);
            txtId = itemView.findViewById(R.id.txt_id_carrito_item);
            txtVendedores = itemView.findViewById(R.id.txt_vendedores_carrito_item);
        }
    }
}