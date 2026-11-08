package com.nexbytes.wpfacturaciondemo.misarticulos;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.nexbytes.wpfacturaciondemo.R;

import java.util.ArrayList;
import java.util.List;
import com.nexbytes.wpfacturaciondemo.util.CodigoProducto;

/** "Más vendidos": un producto por fila con unidades, total y ganancia del vendedor. */
class ArticulosAdapter extends RecyclerView.Adapter<ArticulosAdapter.ViewHolder> {

    private List<ResumenArticulos.Producto> productos = new ArrayList<>();

    void actualizar(List<ResumenArticulos.Producto> nuevos) {
        this.productos = nuevos;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new ViewHolder(LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_articulo_vendido, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        ResumenArticulos.Producto p = productos.get(position);
        Context ctx = holder.itemView.getContext();
        holder.txtNombre.setText(CodigoProducto.conNombre(ctx, p.getNombre(), p.getSku()));
        holder.txtUnidades.setText(ctx.getResources().getQuantityString(
                R.plurals.unidades_articulo, (int) Math.min(p.getUnidades(), Integer.MAX_VALUE), p.getUnidades()));
        holder.txtMontos.setText(ctx.getString(R.string.articulo_montos, p.getTotal(), p.getGanancia()));
    }

    @Override
    public int getItemCount() { return productos.size(); }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView txtNombre, txtUnidades, txtMontos;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            txtNombre = itemView.findViewById(R.id.txt_nombre_articulo);
            txtUnidades = itemView.findViewById(R.id.txt_unidades_articulo);
            txtMontos = itemView.findViewById(R.id.txt_montos_articulo);
        }
    }
}
