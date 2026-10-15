package com.nexbytes.wpfacturaciondemo.vendedor;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.inventario.ItemStockCarrito;

import java.util.List;

public class StockDisponibleAdapter extends RecyclerView.Adapter<StockDisponibleAdapter.ViewHolder> {

    public interface OnStockClickListener {
        void onStockClick(ItemStockCarrito item);
    }

    private List<ItemStockCarrito> items;
    private final OnStockClickListener listener;

    public StockDisponibleAdapter(List<ItemStockCarrito> items, OnStockClickListener listener) {
        this.items = items;
        this.listener = listener;
    }

    public void actualizar(List<ItemStockCarrito> nuevos) {
        this.items = nuevos;
        notifyDataSetChanged();
    }

    public List<ItemStockCarrito> getItems() {
        return items;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_stock_disponible, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        ItemStockCarrito item = items.get(position);
        holder.txtNombre.setText(item.getNombreProducto());
        holder.txtPrecio.setText(holder.itemView.getContext()
                .getString(R.string.formato_total, item.getPrecioBaseCongelado()));
        boolean agotado = item.getCantidadDisponible() <= 0;
        holder.txtStock.setText(agotado
                ? holder.itemView.getContext().getString(R.string.agotado)
                : holder.itemView.getContext().getString(
                        R.string.formato_stock_disponible, item.getCantidadDisponible()));
        holder.txtStock.setTextColor(ContextCompat.getColor(holder.itemView.getContext(),
                agotado ? R.color.rojo_texto : R.color.gris_secundario));
        holder.txtNombre.setTextColor(ContextCompat.getColor(holder.itemView.getContext(),
                agotado ? R.color.gris_texto_secundario : R.color.negro_texto));
        holder.txtPrecio.setTextColor(ContextCompat.getColor(holder.itemView.getContext(),
                agotado ? R.color.gris_texto_secundario : R.color.rojo_texto));
        holder.itemView.setAlpha(1f);
        holder.itemView.setOnClickListener(agotado ? null : v -> listener.onStockClick(item));
        holder.itemView.setClickable(!agotado);
    }

    @Override
    public int getItemCount() { return items != null ? items.size() : 0; }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView txtNombre, txtPrecio, txtStock;
        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            txtNombre = itemView.findViewById(R.id.txt_nombre_disp);
            txtPrecio = itemView.findViewById(R.id.txt_precio_disp);
            txtStock = itemView.findViewById(R.id.txt_stock_disp);
        }
    }
}
