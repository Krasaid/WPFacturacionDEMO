package com.nexbytes.wpfacturaciondemo.corte;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.nexbytes.wpfacturaciondemo.R;

import java.util.List;
import com.nexbytes.wpfacturaciondemo.util.CodigoProducto;

public class TopGananciaAdapter extends RecyclerView.Adapter<TopGananciaAdapter.ViewHolder> {

    private List<VentaResumen> items;

    public TopGananciaAdapter(List<VentaResumen> items) {
        this.items = items;
    }

    public void actualizar(List<VentaResumen> nuevos) {
        this.items = nuevos;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_top_ganancia, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        VentaResumen item = items.get(position);
        holder.txtProducto.setText(CodigoProducto.conNombre(holder.itemView.getContext(),
                item.getNombreProducto(), item.getProductoId()));
        holder.txtVendedor.setText(item.getVendedorNombre() != null ? item.getVendedorNombre() : "");
        holder.txtGanancia.setText(holder.itemView.getContext()
                .getString(R.string.formato_ganancia_extra, item.getGananciaVendedor()));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView txtProducto, txtVendedor, txtGanancia;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            txtProducto = itemView.findViewById(R.id.txt_nombre_producto_top);
            txtVendedor = itemView.findViewById(R.id.txt_vendedor_nombre_top);
            txtGanancia = itemView.findViewById(R.id.txt_ganancia_vendedor_top);
        }
    }
}