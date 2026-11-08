package com.nexbytes.wpfacturaciondemo.admin;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.PopupMenu;
import androidx.recyclerview.widget.RecyclerView;

import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.inventario.ItemStockCarrito;

import java.util.List;
import com.nexbytes.wpfacturaciondemo.util.CodigoProducto;

public class StockCarritoAdapter extends RecyclerView.Adapter<StockCarritoAdapter.ViewHolder> {

    public interface OnStockAccionListener {
        void onRetirarStock(ItemStockCarrito item);
        void onVerHistorial(ItemStockCarrito item);
    }

    private List<ItemStockCarrito> items;
    private final OnStockAccionListener listener;

    public StockCarritoAdapter(List<ItemStockCarrito> items, OnStockAccionListener listener) {
        this.items = items;
        this.listener = listener;
    }

    public StockCarritoAdapter(List<ItemStockCarrito> items) {
        this(items, null);
    }

    public void actualizar(List<ItemStockCarrito> nuevos) {
        this.items = nuevos;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_stock_carrito, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        ItemStockCarrito item = items.get(position);
        holder.txtNombre.setText(CodigoProducto.conNombre(holder.itemView.getContext(),
                item.getNombreProducto(), item.getSku()));
        holder.txtPrecio.setText(holder.itemView.getContext()
                .getString(R.string.formato_total, item.getPrecioBaseCongelado()));
        holder.txtCantidad.setText(holder.itemView.getContext()
                .getString(R.string.formato_stock_carrito, item.getCantidadDisponible()));

        holder.itemView.setOnLongClickListener(v -> {
            mostrarMenu(v, item);
            return true;
        });
    }

    private void mostrarMenu(View anchor, ItemStockCarrito item) {
        PopupMenu menu = new PopupMenu(anchor.getContext(), anchor);
        menu.getMenu().add(0, 1, 0, R.string.retirar_del_carrito);
        menu.getMenu().add(0, 2, 1, R.string.historial_movimientos);
        menu.setOnMenuItemClickListener(menuItem -> {
            if (listener == null) return false;
            if (menuItem.getItemId() == 1) {
                listener.onRetirarStock(item);
                return true;
            }
            if (menuItem.getItemId() == 2) {
                listener.onVerHistorial(item);
                return true;
            }
            return false;
        });
        menu.show();
    }

    @Override
    public int getItemCount() { return items.size(); }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView txtNombre, txtPrecio, txtCantidad;
        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            txtNombre = itemView.findViewById(R.id.txt_nombre_stock_carrito);
            txtPrecio = itemView.findViewById(R.id.txt_precio_stock_carrito);
            txtCantidad = itemView.findViewById(R.id.txt_cantidad_stock_carrito);
        }
    }
}