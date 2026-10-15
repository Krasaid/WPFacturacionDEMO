package com.nexbytes.wpfacturaciondemo.corte;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.util.FechaUtils;
import com.nexbytes.wpfacturaciondemo.vendedor.Venta;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class FacturaDesgloseAdapter extends RecyclerView.Adapter<FacturaDesgloseAdapter.ViewHolder> {

    public interface OnFacturaClickListener {
        void onVerDetalle(Venta venta);
    }

    private List<Venta> facturas;
    private Map<String, List<Venta.ItemVenta>> itemsPorTicket = new HashMap<>();
    private final Set<String> expandidos = new HashSet<>();
    private final OnFacturaClickListener listener;

    public FacturaDesgloseAdapter(List<Venta> facturas) {
        this(facturas, null);
    }

    public FacturaDesgloseAdapter(List<Venta> facturas, @Nullable OnFacturaClickListener listener) {
        this.facturas = facturas;
        this.listener = listener;
    }

    public void actualizar(List<Venta> facturas, Map<String, List<Venta.ItemVenta>> items) {
        this.facturas = facturas;
        this.itemsPorTicket = items;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_factura_desglose, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Venta venta = facturas.get(position);
        Context ctx = holder.itemView.getContext();

        holder.txtHora.setText(FechaUtils.formatearHora(venta.getTimestamp()));
        holder.txtVendedor.setText(venta.getVendedorNombre());
        holder.txtTotal.setText(ctx.getString(R.string.formato_total, venta.getTotalTicket()));

        if (venta.isImpreso()) {
            holder.txtEstado.setText(R.string.impreso);
            holder.txtEstado.setTextColor(ContextCompat.getColor(ctx, R.color.verde_ok));
            holder.txtEstado.setBackgroundResource(R.drawable.bg_chip_ok);
        } else {
            holder.txtEstado.setText(R.string.sin_imprimir);
            holder.txtEstado.setTextColor(ContextCompat.getColor(ctx, R.color.naranja_advertencia));
            holder.txtEstado.setBackgroundResource(R.drawable.bg_chip_advertencia);
        }

        if (venta.isAnulada()) {
            if (holder.txtAnulada != null) holder.txtAnulada.setVisibility(View.VISIBLE);
            holder.txtEstado.setVisibility(View.GONE);
            if (holder.btnImprimir != null) holder.btnImprimir.setVisibility(View.GONE);

            // Total tachado
            holder.txtTotal.setPaintFlags(holder.txtTotal.getPaintFlags() | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
            holder.txtTotal.setTextColor(ContextCompat.getColor(ctx, R.color.gris_secundario));
            holder.itemView.setAlpha(1f);

            if (venta.getAnuladaEn() != null) {
                holder.txtVendedor.setText(ctx.getString(R.string.anulada_a_las,
                        FechaUtils.formatearHora(venta.getAnuladaEn())));
            }
        } else {
            if (holder.txtAnulada != null) holder.txtAnulada.setVisibility(View.GONE);
            holder.txtEstado.setVisibility(View.VISIBLE);
            if (holder.btnImprimir != null) {
                holder.btnImprimir.setVisibility(View.VISIBLE);
                holder.btnImprimir.setAlpha(1f);
                holder.btnImprimir.setOnClickListener(v -> {
                    if (listener != null) listener.onVerDetalle(venta);
                });
            }
            holder.txtTotal.setPaintFlags(
                    holder.txtTotal.getPaintFlags() & ~android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
            holder.txtTotal.setTextColor(ContextCompat.getColor(ctx, R.color.rojo_texto));
            holder.itemView.setAlpha(1f);
        }

        boolean expandido = expandidos.contains(venta.getId());
        holder.contenedorItems.setVisibility(expandido ? View.VISIBLE : View.GONE);
        holder.imgExpandir.setRotation(expandido ? 180 : 0);

        if (expandido) pintarItems(holder.contenedorItems, venta.getId());

        holder.contenedorCabecera.setOnClickListener(v -> {
            if (expandidos.contains(venta.getId())) {
                expandidos.remove(venta.getId());
            } else {
                expandidos.add(venta.getId());
            }
            notifyItemChanged(position);
        });

        holder.contenedorCabecera.setOnLongClickListener(v -> {
            if (listener != null) {
                listener.onVerDetalle(venta);
                return true;
            }
            return false;
        });
    }

    private void pintarItems(LinearLayout contenedor, String ticketId) {
        contenedor.removeAllViews();
        List<Venta.ItemVenta> items = itemsPorTicket.get(ticketId);

        if (items == null || items.isEmpty()) {
            TextView vacio = new TextView(contenedor.getContext());
            vacio.setText(R.string.sin_detalle_disponible);
            vacio.setTextSize(12);
            contenedor.addView(vacio);
            return;
        }

        for (Venta.ItemVenta item : items) {
            View fila = LayoutInflater.from(contenedor.getContext())
                    .inflate(R.layout.item_linea_desglose, contenedor, false);

            ((TextView) fila.findViewById(R.id.txt_producto_linea))
                    .setText(item.nombreProducto);
            ((TextView) fila.findViewById(R.id.txt_cantidad_linea))
                    .setText(contenedor.getContext().getString(R.string.formato_cantidad_x, item.cantidad));
            ((TextView) fila.findViewById(R.id.txt_subtotal_linea))
                    .setText(contenedor.getContext().getString(R.string.formato_total, item.subtotal));

            TextView txtExtra = fila.findViewById(R.id.txt_extra_linea);
            StringBuilder detalleLine = new StringBuilder();
            if (item.descuentoPorcentaje > 0) {
                detalleLine.append(contenedor.getContext().getString(R.string.formato_descuento_linea, item.descuentoPorcentaje, item.descuentoMonto));
            }
            if (item.gananciaVendedor > 0) {
                if (detalleLine.length() > 0) detalleLine.append(" ");
                detalleLine.append(contenedor.getContext().getString(R.string.formato_extra, item.gananciaVendedor));
            }
            if (detalleLine.length() > 0) {
                txtExtra.setVisibility(View.VISIBLE);
                txtExtra.setText(detalleLine.toString());
            } else {
                txtExtra.setVisibility(View.GONE);
            }

            contenedor.addView(fila);
        }
    }

    @Override
    public int getItemCount() { return facturas.size(); }

    static class ViewHolder extends RecyclerView.ViewHolder {
        View contenedorCabecera;
        LinearLayout contenedorItems;
        ImageView imgExpandir;
        ImageButton btnImprimir;
        TextView txtHora, txtVendedor, txtTotal, txtEstado, txtAnulada;

        ViewHolder(@NonNull View v) {
            super(v);
            contenedorCabecera = v.findViewById(R.id.contenedor_cabecera_factura);
            contenedorItems = v.findViewById(R.id.contenedor_items_desglose);
            imgExpandir = v.findViewById(R.id.img_expandir);
            btnImprimir = v.findViewById(R.id.btn_imprimir_fila);
            txtHora = v.findViewById(R.id.txt_hora_desglose);
            txtVendedor = v.findViewById(R.id.txt_vendedor_desglose);
            txtTotal = v.findViewById(R.id.txt_total_desglose);
            txtEstado = v.findViewById(R.id.txt_estado_impreso);
            txtAnulada = v.findViewById(R.id.txt_anulada);
        }
    }
}
