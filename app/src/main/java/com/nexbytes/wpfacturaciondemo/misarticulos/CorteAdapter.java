package com.nexbytes.wpfacturaciondemo.misarticulos;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.nexbytes.wpfacturaciondemo.R;

import java.util.ArrayList;
import java.util.List;
import com.nexbytes.wpfacturaciondemo.util.CodigoProducto;

/** Corte de artículos del día: una fila por producto; las que no cuadran, en rojo. */
class CorteAdapter extends RecyclerView.Adapter<CorteAdapter.ViewHolder> {

    private List<CorteArticulos.Fila> filas = new ArrayList<>();
    private boolean sinMovimientos;
    private boolean separarVendedores;

    void actualizar(CorteArticulos.Corte corte) {
        this.filas = corte.getFilas();
        this.sinMovimientos = corte.isSinMovimientos();
        this.separarVendedores = corte.hayVentasDeOtros();
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new ViewHolder(LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_corte_articulo, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        CorteArticulos.Fila f = filas.get(position);
        Context ctx = holder.itemView.getContext();
        holder.txtNombre.setText(CodigoProducto.conNombre(ctx, f.getNombre(), f.getSku()));

        if (sinMovimientos) {
            // Días sin historial: solo lo vendido y lo que queda (si se sabe)
            holder.txtDesglose.setText(f.getQueda() != null
                    ? ctx.getString(R.string.corte_sin_desglose, f.getVendido(), f.getQueda())
                    : ctx.getString(R.string.corte_sin_desglose_sin_queda, f.getVendido()));
        } else {
            holder.txtDesglose.setText(ctx.getString(R.string.corte_desglose, f.getInicio(), f.getRecibido(),
                    f.getVendido(), f.getDevuelto(), f.getRetirado(), f.getQueda() != null ? f.getQueda() : 0));
        }

        if (separarVendedores && !sinMovimientos) {
            holder.txtPorVendedor.setVisibility(View.VISIBLE);
            holder.txtPorVendedor.setText(ctx.getString(R.string.corte_por_vendedor,
                    f.getVendidoPorTi(), f.getVendidoPorOtros()));
        } else {
            holder.txtPorVendedor.setVisibility(View.GONE);
        }

        boolean cuadra = sinMovimientos || f.cuadra();
        holder.itemView.setBackgroundColor(cuadra ? 0
                : ContextCompat.getColor(ctx, R.color.fondo_no_cuadra));
        if (cuadra) {
            holder.txtAviso.setVisibility(View.GONE);
        } else {
            holder.txtAviso.setVisibility(View.VISIBLE);
            holder.txtAviso.setText(ctx.getString(R.string.corte_no_cuadra, f.getEsperado(), f.getQueda()));
        }
    }

    @Override
    public int getItemCount() { return filas.size(); }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView txtNombre, txtDesglose, txtPorVendedor, txtAviso;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            txtNombre = itemView.findViewById(R.id.txt_nombre_corte);
            txtDesglose = itemView.findViewById(R.id.txt_desglose_corte);
            txtPorVendedor = itemView.findViewById(R.id.txt_por_vendedor_corte);
            txtAviso = itemView.findViewById(R.id.txt_aviso_corte);
        }
    }
}
