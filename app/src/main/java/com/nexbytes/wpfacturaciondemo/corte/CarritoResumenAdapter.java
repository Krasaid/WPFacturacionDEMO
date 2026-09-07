package com.nexbytes.wpfacturaciondemo.corte;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.nexbytes.wpfacturaciondemo.R;

import java.util.List;

public class CarritoResumenAdapter extends RecyclerView.Adapter<CarritoResumenAdapter.ViewHolder> {

    public interface OnCarritoClickListener {
        void onCarritoClick(String carritoId);
    }

    private List<ResumenCarrito> items;
    private final OnCarritoClickListener listener;

    public CarritoResumenAdapter(List<ResumenCarrito> items, OnCarritoClickListener listener) {
        this.items = items;
        this.listener = listener;
    }

    public CarritoResumenAdapter(List<ResumenCarrito> items) {
        this(items, null);
    }

    public void actualizar(List<ResumenCarrito> nuevos) {
        this.items = nuevos;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_carrito_resumen, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        ResumenCarrito item = items.get(position);
        holder.txtNombre.setText(item.getNombreCarrito() != null ? item.getNombreCarrito() : "Carrito " + item.getCarritoId());
        if (item.getResumen() != null) {
            holder.txtTotal.setText(holder.itemView.getContext()
                    .getString(R.string.formato_total, item.getResumen().getTotalVendido()));
            holder.txtGananciaEmpresa.setText(holder.itemView.getContext()
                    .getString(R.string.formato_ganancia_empresa, item.getResumen().getGananciaEmpresa()));
        }
        holder.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onCarritoClick(item.getCarritoId());
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView txtNombre, txtTotal, txtGananciaEmpresa;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            txtNombre = itemView.findViewById(R.id.txt_nombre_carrito);
            txtTotal = itemView.findViewById(R.id.txt_total_carrito);
            txtGananciaEmpresa = itemView.findViewById(R.id.txt_ganancia_empresa_carrito);
        }
    }
}