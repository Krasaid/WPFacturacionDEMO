package com.nexbytes.wpfacturaciondemo.admin;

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
        // Los tres primeros destacados
        holder.txtPosicion.setTextColor(ContextCompat.getColor(ctx,
                position < 3 ? R.color.rojo_wp : R.color.gris_texto_secundario));

        holder.txtNombre.setText(p.getNombre());
        holder.txtUnidades.setText(ctx.getString(R.string.formato_unidades_vendidas,
                p.getUnidadesVendidas()));
        holder.txtRecaudado.setText(ctx.getString(R.string.formato_total, p.getTotalRecaudado()));
        holder.txtDetalle.setText(ctx.getString(R.string.detalle_producto_vendido,
                p.getVecesEnTickets(), p.getGananciaEmpresa()));
    }

    @Override
    public int getItemCount() { return items.size(); }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView txtPosicion, txtNombre, txtDetalle, txtUnidades, txtRecaudado;

        ViewHolder(@NonNull View v) {
            super(v);
            txtPosicion = v.findViewById(R.id.txt_posicion_rep);
            txtNombre = v.findViewById(R.id.txt_nombre_rep);
            txtDetalle = v.findViewById(R.id.txt_detalle_rep);
            txtUnidades = v.findViewById(R.id.txt_unidades_rep);
            txtRecaudado = v.findViewById(R.id.txt_recaudado_rep);
        }
    }
}
