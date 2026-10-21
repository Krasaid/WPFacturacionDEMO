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
import com.nexbytes.wpfacturaciondemo.inventario.MovimientoStock;
import com.nexbytes.wpfacturaciondemo.util.FechaUtils;

import java.util.ArrayList;
import java.util.List;

public class MovimientoAdapter extends RecyclerView.Adapter<MovimientoAdapter.ViewHolder> {

    private List<MovimientoStock> items = new ArrayList<>();

    public void actualizar(List<MovimientoStock> nuevos) {
        this.items = nuevos;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_movimiento, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        MovimientoStock m = items.get(position);
        Context ctx = holder.itemView.getContext();

        holder.txtTipo.setText(etiquetaTipo(m.getTipo()));

        long conSigno = MovimientoStock.cantidadConSigno(m.getTipo(), m.getCantidad());
        holder.txtCantidad.setText(ctx.getString(R.string.formato_movimiento_cantidad, conSigno));
        holder.txtCantidad.setTextColor(ContextCompat.getColor(ctx,
                conSigno < 0 ? R.color.rojo_texto : R.color.verde_ok));

        holder.txtAntesDespues.setText(ctx.getString(
                m.isAlAlmacen() ? R.string.formato_movimiento_almacen : R.string.formato_movimiento_carrito,
                m.getAntes(), m.getDespues()));

        holder.txtQuien.setText(ctx.getString(R.string.formato_movimiento_quien,
                FechaUtils.formatearFechaHora(m.getFecha()),
                m.getNombre() != null ? m.getNombre() : ""));

        if (m.getRef() != null) {
            holder.txtRef.setVisibility(View.VISIBLE);
            holder.txtRef.setText(ctx.getString(R.string.formato_movimiento_ref, m.getRef()));
        } else {
            holder.txtRef.setVisibility(View.GONE);
        }
    }

    private static int etiquetaTipo(String tipo) {
        if (MovimientoStock.VENTA.equals(tipo)) return R.string.movimiento_venta;
        if (MovimientoStock.ANULACION.equals(tipo)) return R.string.movimiento_anulacion;
        if (MovimientoStock.RETIRO.equals(tipo)) return R.string.movimiento_retiro;
        return R.string.movimiento_envio;
    }

    @Override
    public int getItemCount() { return items.size(); }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView txtTipo, txtCantidad, txtAntesDespues, txtQuien, txtRef;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            txtTipo = itemView.findViewById(R.id.txt_tipo_movimiento);
            txtCantidad = itemView.findViewById(R.id.txt_cantidad_movimiento);
            txtAntesDespues = itemView.findViewById(R.id.txt_antes_despues_movimiento);
            txtQuien = itemView.findViewById(R.id.txt_quien_movimiento);
            txtRef = itemView.findViewById(R.id.txt_ref_movimiento);
        }
    }
}
