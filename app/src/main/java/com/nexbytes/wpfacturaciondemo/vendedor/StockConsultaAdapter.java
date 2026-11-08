package com.nexbytes.wpfacturaciondemo.vendedor;

import android.content.Context;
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
import com.nexbytes.wpfacturaciondemo.util.CodigoProducto;

public class StockConsultaAdapter extends RecyclerView.Adapter<StockConsultaAdapter.ViewHolder> {

    private List<ItemStockCarrito> items;

    public StockConsultaAdapter(List<ItemStockCarrito> items) {
        this.items = items;
    }

    public void actualizar(List<ItemStockCarrito> nuevos) {
        this.items = nuevos;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_stock_consulta, parent, false);
        return new ViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        ItemStockCarrito item = items.get(position);
        Context ctx = holder.itemView.getContext();

        holder.txtNombre.setText(CodigoProducto.conNombre(ctx, item.getNombreProducto(), item.getSku()));
        holder.txtPrecio.setText(ctx.getString(R.string.formato_precio_base,
                item.getPrecioBaseCongelado()));

        long cantidad = item.getCantidadDisponible();
        holder.txtNombre.setTextColor(ContextCompat.getColor(ctx,
                cantidad <= 0 ? R.color.gris_texto_secundario : R.color.negro_texto));

        if (cantidad <= 0) {
            holder.txtCantidad.setText(R.string.agotado);
            holder.txtCantidad.setTextColor(ContextCompat.getColor(ctx, R.color.rojo_texto));
            holder.itemView.setAlpha(1f);
        } else {
            holder.txtCantidad.setText(ctx.getString(R.string.formato_unidades, cantidad));
            // Aviso visual cuando quedan pocas unidades
            holder.txtCantidad.setTextColor(ContextCompat.getColor(ctx,
                    cantidad <= 5 ? R.color.naranja_advertencia : R.color.verde_ok));
            holder.itemView.setAlpha(1f);
        }
    }

    @Override
    public int getItemCount() { return items.size(); }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView txtNombre, txtCantidad, txtPrecio;
        ViewHolder(@NonNull View v) {
            super(v);
            txtNombre = v.findViewById(R.id.txt_nombre_stock);
            txtCantidad = v.findViewById(R.id.txt_cantidad_stock);
            txtPrecio = v.findViewById(R.id.txt_precio_stock);
        }
    }
}
