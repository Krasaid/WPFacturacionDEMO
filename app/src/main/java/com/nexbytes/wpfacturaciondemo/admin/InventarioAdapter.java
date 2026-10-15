package com.nexbytes.wpfacturaciondemo.admin;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.PopupMenu;
import androidx.cardview.widget.CardView;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.inventario.ProductoInventario;

import java.util.List;

public class InventarioAdapter extends RecyclerView.Adapter<InventarioAdapter.ViewHolder> {

    public interface OnAccionProductoListener {
        void onEditar(ProductoInventario producto);
        void onEliminar(ProductoInventario producto);
        void onAgregarStock(ProductoInventario producto);
        void onEnviarACarrito(ProductoInventario producto);
    }

    private List<ProductoInventario> productos;
    private final OnAccionProductoListener listener;

    public InventarioAdapter(List<ProductoInventario> productos, OnAccionProductoListener listener) {
        this.productos = productos;
        this.listener = listener;
    }

    public void actualizar(List<ProductoInventario> nuevos) {
        this.productos = nuevos;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_producto_inventario, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        ProductoInventario producto = productos.get(position);
        Context context = holder.itemView.getContext();
        boolean agotado = producto.getStockAlmacen() <= 0;

        ((CardView) holder.itemView).setCardBackgroundColor(ContextCompat.getColor(context,
                agotado ? R.color.fondo_producto_agotado : R.color.superficie));
        holder.txtNombre.setTextColor(ContextCompat.getColor(context,
                agotado ? R.color.gris_texto_secundario : R.color.negro_texto));

        holder.txtNombre.setText(producto.getNombre());
        holder.txtPrecio.setText(context.getString(R.string.formato_total, producto.getPrecioBase()));

        if (agotado) {
            holder.txtStock.setText(R.string.agotado_en_bodega);
            holder.txtStock.setTextColor(ContextCompat.getColor(context, R.color.gris_texto_secundario));
        } else {
            holder.txtStock.setText(context.getString(R.string.formato_stock_almacen, producto.getStockAlmacen()));
            holder.txtStock.setTextColor(ContextCompat.getColor(context, R.color.gris_texto_secundario));
        }

        double precioCompra = producto.getPrecioCompra();

        if (precioCompra <= 0) {
            holder.txtPrecio.setText(R.string.falta_precio_compra);
            holder.txtPrecio.setTextColor(ContextCompat.getColor(context, R.color.naranja_advertencia));
        } else {
            double margen = producto.getPrecioBase() - precioCompra;
            holder.txtPrecio.setText(context.getString(R.string.detalle_producto_inv,
                    precioCompra, producto.getPrecioBase(), margen));
            holder.txtPrecio.setTextColor(ContextCompat.getColor(context, R.color.gris_secundario));
        }

        if (agotado) {
            holder.txtPrecio.setTextColor(ContextCompat.getColor(context, R.color.gris_texto_secundario));
        }
        holder.btnMenu.setOnClickListener(v -> mostrarMenu(v, producto));
    }

    private void mostrarMenu(View anchor, ProductoInventario producto) {
        PopupMenu menu = new PopupMenu(anchor.getContext(), anchor);
        menu.getMenuInflater().inflate(R.menu.menu_item_producto, menu.getMenu());

        // Sin stock en bodega no hay nada que enviar
        menu.getMenu().findItem(R.id.accion_enviar_carrito)
                .setEnabled(producto.getStockAlmacen() > 0);

        menu.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == R.id.accion_editar) { listener.onEditar(producto); return true; }
            if (id == R.id.accion_restock) { listener.onAgregarStock(producto); return true; }
            if (id == R.id.accion_enviar_carrito) { listener.onEnviarACarrito(producto); return true; }
            if (id == R.id.accion_eliminar) { listener.onEliminar(producto); return true; }
            return false;
        });
        menu.show();
    }

    @Override
    public int getItemCount() { return productos.size(); }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView txtNombre, txtPrecio, txtStock;
        ImageButton btnMenu;
        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            txtNombre = itemView.findViewById(R.id.txt_nombre_producto_inv);
            txtPrecio = itemView.findViewById(R.id.txt_precio_producto_inv);
            txtStock = itemView.findViewById(R.id.txt_stock_producto_inv);
            btnMenu = itemView.findViewById(R.id.btn_menu_producto);
        }
    }
}
