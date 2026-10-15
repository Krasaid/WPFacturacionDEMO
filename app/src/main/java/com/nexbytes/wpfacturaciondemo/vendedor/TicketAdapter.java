package com.nexbytes.wpfacturaciondemo.vendedor;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.PopupMenu;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.nexbytes.wpfacturaciondemo.R;

import java.util.List;

public class TicketAdapter extends RecyclerView.Adapter<TicketAdapter.ViewHolder> {

    public interface TicketListener {
        void onValidezCambiada();
        void onEditarCantidad(ItemTicket item);
        void onEditarPrecio(ItemTicket item);
        void onEliminarItem(ItemTicket item);
    }

    private List<ItemTicket> items;
    private final TicketListener listener;

    public TicketAdapter(List<ItemTicket> items, TicketListener listener) {
        this.items = items;
        this.listener = listener;
    }

    public void actualizar(List<ItemTicket> nuevos) {
        this.items = nuevos;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_ticket, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        ItemTicket item = items.get(position);
        holder.bind(item, listener);
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView txtNombre, txtCantidad, txtDescuento, txtAvisoDescuento, txtPrecioTicket, txtPrecioFinal;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            txtNombre = itemView.findViewById(R.id.txt_nombre_producto);
            txtCantidad = itemView.findViewById(R.id.txt_cantidad);
            txtDescuento = itemView.findViewById(R.id.txt_descuento_producto);
            txtAvisoDescuento = itemView.findViewById(R.id.txt_aviso_descuento);
            txtPrecioTicket = itemView.findViewById(R.id.txt_precio_ticket);
            txtPrecioFinal = itemView.findViewById(R.id.txt_precio_final_linea);
        }

        void bind(ItemTicket item, TicketListener listener) {
            Context ctx = itemView.getContext();
            txtNombre.setText(item.getNombreProducto());
            txtCantidad.setText(ctx.getString(R.string.formato_cantidad, item.getCantidad()));
            txtPrecioTicket.setText(ctx.getString(R.string.formato_precio_unitario, item.getPrecioVentaUnitario()));

            // Marca visual si el precio es inválido
            txtPrecioTicket.setTextColor(ContextCompat.getColor(ctx,
                    item.isPrecioValido() ? R.color.negro_texto : R.color.rojo_texto));

            if (item.getDescuentoMax() > 0) {
                item.setDescuentoAplicado((int) item.getDescuentoMax());

                txtDescuento.setVisibility(View.VISIBLE);
                txtDescuento.setText(ctx.getString(
                        R.string.descuento_habilitado, item.getDescuentoMax()));

                if (item.fueRecortado()) {
                    txtAvisoDescuento.setVisibility(View.VISIBLE);
                    txtAvisoDescuento.setText(ctx.getString(
                            R.string.descuento_recortado, item.getDescuentoEfectivo()));
                } else {
                    txtAvisoDescuento.setVisibility(View.GONE);
                }
            } else {
                txtDescuento.setVisibility(View.GONE);
                txtAvisoDescuento.setVisibility(View.GONE);
            }

            actualizarVistaPrecioFinal(item);

            itemView.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onEditarPrecio(item);
                }
            });

            itemView.setOnLongClickListener(v -> {
                PopupMenu menu = new PopupMenu(v.getContext(), v);
                menu.getMenu().add(0, 1, 0, R.string.editar_cantidad);
                menu.getMenu().add(0, 2, 0, R.string.eliminar);
                menu.setOnMenuItemClickListener(menuItem -> {
                    if (menuItem.getItemId() == 1) {
                        if (listener != null) listener.onEditarCantidad(item);
                        return true;
                    } else if (menuItem.getItemId() == 2) {
                        if (listener != null) listener.onEliminarItem(item);
                        return true;
                    }
                    return false;
                });
                menu.show();
                return true;
            });
        }

        private void actualizarVistaPrecioFinal(ItemTicket item) {
            if (item.getDescuentoMax() > 0) {
                txtPrecioFinal.setVisibility(View.VISIBLE);
                txtPrecioFinal.setText(itemView.getContext().getString(
                        R.string.precio_con_descuento, item.getPrecioFinal(), item.getSubtotal()));
            } else {
                txtPrecioFinal.setVisibility(View.GONE);
            }
        }
    }
}