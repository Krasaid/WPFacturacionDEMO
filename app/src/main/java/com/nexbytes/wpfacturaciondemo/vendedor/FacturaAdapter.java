package com.nexbytes.wpfacturaciondemo.vendedor;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.util.FechaUtils;

import java.util.List;

public class FacturaAdapter extends RecyclerView.Adapter<FacturaAdapter.ViewHolder> {

    public interface OnFacturaClickListener {
        void onFacturaClick(Venta venta);
    }

    private List<Venta> facturas;
    private final OnFacturaClickListener listener;

    public FacturaAdapter(List<Venta> facturas, OnFacturaClickListener listener) {
        this.facturas = facturas;
        this.listener = listener;
    }

    public void actualizar(List<Venta> nuevas) {
        this.facturas = nuevas;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_factura, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Venta venta = facturas.get(position);
        holder.txtHora.setText(FechaUtils.formatearHora(venta.getTimestamp()));
        
        holder.txtEstadoImpresion.setVisibility(venta.isImpreso() ? View.GONE : View.VISIBLE);
        
        holder.txtProducto.setText(holder.itemView.getContext()
                .getString(R.string.formato_producto_cantidad, venta.getNombreProducto(), venta.getCantidad()));
        holder.txtTotal.setText(holder.itemView.getContext()
                .getString(R.string.formato_total, venta.getTotalTicket()));
        holder.itemView.setOnClickListener(v -> listener.onFacturaClick(venta));
    }

    @Override
    public int getItemCount() { return facturas.size(); }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView txtHora, txtEstadoImpresion, txtProducto, txtTotal;
        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            txtHora = itemView.findViewById(R.id.txt_hora_factura);
            txtEstadoImpresion = itemView.findViewById(R.id.txt_estado_impresion);
            txtProducto = itemView.findViewById(R.id.txt_producto_factura);
            txtTotal = itemView.findViewById(R.id.txt_total_factura);
        }
    }
}