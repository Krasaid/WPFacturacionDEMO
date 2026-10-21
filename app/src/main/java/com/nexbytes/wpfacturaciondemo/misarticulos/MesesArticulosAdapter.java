package com.nexbytes.wpfacturaciondemo.misarticulos;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.nexbytes.wpfacturaciondemo.R;

import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Año: una fila por mes con artículos, tickets, total y ganancia (sin lista de productos). */
class MesesArticulosAdapter extends RecyclerView.Adapter<MesesArticulosAdapter.ViewHolder> {

    private static final Locale ES_SV = Locale.forLanguageTag("es-SV");
    private List<ResumenAnio.Mes> meses = new ArrayList<>();

    void actualizar(List<ResumenAnio.Mes> nuevos) {
        this.meses = nuevos;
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
        ResumenAnio.Mes m = meses.get(position);
        Context ctx = holder.itemView.getContext();
        String nombre = YearMonth.parse(m.getClave()).getMonth().getDisplayName(TextStyle.FULL, ES_SV);
        holder.txtNombre.setText(nombre.substring(0, 1).toUpperCase(ES_SV) + nombre.substring(1));
        holder.txtUnidades.setText(ctx.getResources().getQuantityString(
                R.plurals.unidades_articulo, (int) Math.min(m.getArticulos(), Integer.MAX_VALUE), m.getArticulos()));
        holder.txtMontos.setText(ctx.getString(R.string.mes_montos, m.getTickets(), m.getTotal(), m.getGanancia()));
        // Meses sin ventas, atenuados
        holder.itemView.setAlpha(m.getTickets() == 0 ? 0.45f : 1f);
    }

    @Override
    public int getItemCount() { return meses.size(); }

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
