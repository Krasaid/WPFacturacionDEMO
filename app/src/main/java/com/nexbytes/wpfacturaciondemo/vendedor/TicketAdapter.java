package com.nexbytes.wpfacturaciondemo.vendedor;

import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.PopupMenu;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.nexbytes.wpfacturaciondemo.R;

import java.util.List;
import java.util.Locale;

public class TicketAdapter extends RecyclerView.Adapter<TicketAdapter.ViewHolder> {

    public interface TicketListener {
        void onValidezCambiada();
        void onEditarCantidad(ItemTicket item);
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
        TextView txtNombre, txtCantidad, txtDescuento, txtAvisoDescuento, txtPrecioFinal;
        TextInputLayout inputLayoutPrecio;
        TextInputEditText editPrecio;
        TextWatcher watcherActual;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            txtNombre = itemView.findViewById(R.id.txt_nombre_producto);
            txtCantidad = itemView.findViewById(R.id.txt_cantidad);
            txtDescuento = itemView.findViewById(R.id.txt_descuento_producto);
            txtAvisoDescuento = itemView.findViewById(R.id.txt_aviso_descuento);
            txtPrecioFinal = itemView.findViewById(R.id.txt_precio_final_linea);
            inputLayoutPrecio = itemView.findViewById(R.id.input_layout_precio);
            editPrecio = itemView.findViewById(R.id.edit_precio_venta);
        }

        void bind(ItemTicket item, TicketListener listener) {
            txtNombre.setText(item.getNombreProducto());
            txtCantidad.setText(itemView.getContext()
                    .getString(R.string.formato_cantidad, item.getCantidad()));

            if (item.getDescuentoMax() > 0) {
                item.setDescuentoAplicado((int) item.getDescuentoMax());

                txtDescuento.setVisibility(View.VISIBLE);
                txtDescuento.setText(itemView.getContext().getString(
                        R.string.descuento_habilitado, item.getDescuentoMax()));

                if (item.fueRecortado()) {
                    txtAvisoDescuento.setVisibility(View.VISIBLE);
                    txtAvisoDescuento.setText(itemView.getContext().getString(
                            R.string.descuento_recortado, item.getDescuentoEfectivo()));
                } else {
                    txtAvisoDescuento.setVisibility(View.GONE);
                }
            } else {
                txtDescuento.setVisibility(View.GONE);
                txtAvisoDescuento.setVisibility(View.GONE);
            }

            if (watcherActual != null) {
                editPrecio.removeTextChangedListener(watcherActual);
            }

            editPrecio.setText(String.format(Locale.US, "%.2f", item.getPrecioVentaUnitario()));
            aplicarEstiloValidez(item.isPrecioValido());
            actualizarVistaPrecioFinal(item);

            watcherActual = new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
                @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}

                @Override
                public void afterTextChanged(Editable s) {
                    validarPrecio(item, s.toString(), listener);
                }
            };
            editPrecio.addTextChangedListener(watcherActual);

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

        private void validarPrecio(ItemTicket item, String texto, TicketListener listener) {
            double precioIngresado;
            try {
                precioIngresado = Double.parseDouble(texto);
            } catch (NumberFormatException e) {
                precioIngresado = -1;
            }

            item.setPrecioVentaUnitario(Math.max(precioIngresado, 0));
            boolean esValido = precioIngresado >= item.getPrecioBaseCongelado();
            item.setPrecioValido(esValido);

            if (item.getDescuentoMax() > 0) {
                if (item.fueRecortado()) {
                    txtAvisoDescuento.setVisibility(View.VISIBLE);
                    txtAvisoDescuento.setText(itemView.getContext().getString(
                            R.string.descuento_recortado, item.getDescuentoEfectivo()));
                } else {
                    txtAvisoDescuento.setVisibility(View.GONE);
                }
            }

            aplicarEstiloValidez(esValido);
            actualizarVistaPrecioFinal(item);

            if (!esValido) {
                inputLayoutPrecio.setError(itemView.getContext().getString(
                        R.string.error_precio_bajo, item.getPrecioBaseCongelado()));
            } else {
                inputLayoutPrecio.setError(null);
            }

            if (listener != null) {
                listener.onValidezCambiada();
            }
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

        private void aplicarEstiloValidez(boolean valido) {
            int color = valido
                    ? ContextCompat.getColor(itemView.getContext(), R.color.gris_texto_secundario)
                    : ContextCompat.getColor(itemView.getContext(), R.color.rojo_wp);
            inputLayoutPrecio.setBoxStrokeColor(color);
        }
    }
}