package com.nexbytes.wpfacturaciondemo.corte;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.nexbytes.wpfacturaciondemo.R;

import java.util.List;

public class ResumenVendedorAdapter extends RecyclerView.Adapter<ResumenVendedorAdapter.ViewHolder> {

    private List<ResumenVendedor> items;

    public ResumenVendedorAdapter(List<ResumenVendedor> items) {
        this.items = items;
    }

    public void actualizar(List<ResumenVendedor> nuevos) {
        this.items = nuevos;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_resumen_vendedor, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        ResumenVendedor rv = items.get(position);
        Context ctx = holder.itemView.getContext();

        holder.txtNombre.setText(rv.getNombre());
        holder.txtVentas.setText(ctx.getResources().getQuantityString(
                R.plurals.ventas_realizadas, rv.getCantidadVentas(), rv.getCantidadVentas()));
        holder.txtTotal.setText(ctx.getString(R.string.formato_total, rv.getTotalVendido()));
        holder.txtEmpresa.setText(ctx.getString(R.string.formato_total, rv.getGananciaEmpresa()));
        holder.txtComision.setText(ctx.getString(R.string.formato_total, rv.getGananciaVendedor()));
    }

    @Override
    public int getItemCount() {
        return items != null ? items.size() : 0;
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView txtNombre, txtVentas, txtTotal, txtEmpresa, txtComision;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            txtNombre = itemView.findViewById(R.id.txt_nombre_vendedor);
            txtVentas = itemView.findViewById(R.id.txt_ventas_vendedor);
            txtTotal = itemView.findViewById(R.id.txt_total_vendedor);
            txtEmpresa = itemView.findViewById(R.id.txt_ganancia_empresa_vend);
            txtComision = itemView.findViewById(R.id.txt_comision_vendedor);
        }
    }
}