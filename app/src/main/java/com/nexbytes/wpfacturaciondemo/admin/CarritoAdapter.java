package com.nexbytes.wpfacturaciondemo.admin;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.firestore.DocumentSnapshot;
import com.nexbytes.wpfacturaciondemo.R;

import java.util.List;

public class CarritoAdapter extends RecyclerView.Adapter<CarritoAdapter.ViewHolder> {

    public interface OnCarritoClickListener {
        void onCarritoClick(DocumentSnapshot carritoDoc);
    }

    private List<DocumentSnapshot> carritos;
    private final OnCarritoClickListener listener;

    public CarritoAdapter(List<DocumentSnapshot> carritos, OnCarritoClickListener listener) {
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
        String nombre = doc.getString("nombre");
        holder.txtNombre.setText(nombre != null ? nombre : doc.getId());
        holder.txtId.setText(holder.itemView.getContext().getString(R.string.formato_id_carrito, doc.getId()));
        holder.itemView.setOnClickListener(v -> listener.onCarritoClick(doc));
    }

    @Override
    public int getItemCount() { return carritos.size(); }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView txtNombre, txtId;
        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            txtNombre = itemView.findViewById(R.id.txt_nombre_carrito_item);
            txtId = itemView.findViewById(R.id.txt_id_carrito_item);
        }
    }
}