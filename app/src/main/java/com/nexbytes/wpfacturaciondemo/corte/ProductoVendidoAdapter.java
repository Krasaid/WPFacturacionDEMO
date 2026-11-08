package com.nexbytes.wpfacturaciondemo.corte;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.nexbytes.wpfacturaciondemo.R;

import java.util.List;
import com.nexbytes.wpfacturaciondemo.util.CodigoProducto;

public class ProductoVendidoAdapter extends RecyclerView.Adapter<ProductoVendidoAdapter.ViewHolder> {

    private List<ProductoVendido> items;

    public ProductoVendidoAdapter(List<ProductoVendido> items) {
        this.items = items;
    }

    public void actualizar(List<ProductoVendido> nuevos) {
        this.items = nuevos;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_producto_vendido, parent, false);
        return new ViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        ProductoVendido p = items.get(position);
        Context ctx = holder.itemView.getContext();

        holder.txtPosicion.setText(String.valueOf(position + 1));
        // Los tres primeros en rojo: son los que importan
        holder.txtPosicion.setTextColor(ContextCompat.getColor(ctx,
                position < 3 ? R.color.rojo_texto : R.color.gris_secundario));

        holder.txtNombre.setText(p.getNombre());
        holder.txtUnidades.setText(ctx.getString(R.string.formato_uds, p.getUnidadesVendidas()));
        holder.txtDetalle.setText(CodigoProducto.conLinea(ctx, ctx.getString(R.string.detalle_producto_rep,
                p.getTotalRecaudado(), p.getGananciaEmpresa(), p.getVecesEnTickets()), p.getSku()));
    }

    @Override
    public int getItemCount() { return items != null ? items.size() : 0; }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView txtPosicion, txtNombre, txtUnidades, txtDetalle;
        ViewHolder(@NonNull View v) {
            super(v);
            txtPosicion = v.findViewById(R.id.txt_posicion);
            txtNombre = v.findViewById(R.id.txt_nombre_producto_rep);
            txtUnidades = v.findViewById(R.id.txt_unidades_rep);
            txtDetalle = v.findViewById(R.id.txt_detalle_rep);
        }
    }
}