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

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import com.nexbytes.wpfacturaciondemo.util.CodigoProducto;

public class InventarioAdapter extends RecyclerView.Adapter<InventarioAdapter.ViewHolder> {

    public interface OnAccionProductoListener {
        void onEditar(ProductoInventario producto);
        void onEliminar(ProductoInventario producto);
        void onAgregarStock(ProductoInventario producto);
        void onEnviarACarrito(ProductoInventario producto);
        /** Abre la Bitácora de stock filtrada por el producto. */
        void onVerMovimientos(ProductoInventario producto);
        /** Solo en productos inactivos (fusionados o eliminados). */
        void onReactivar(ProductoInventario producto);
    }

    private List<ProductoInventario> productos;
    /** sku -> nombre, para decir con qué producto se fusionó uno inactivo. */
    private Map<String, String> nombresPorSku = new HashMap<>();
    private final OnAccionProductoListener listener;

    public InventarioAdapter(List<ProductoInventario> productos, OnAccionProductoListener listener) {
        this.productos = productos;
        this.listener = listener;
    }

    public void actualizar(List<ProductoInventario> nuevos) {
        this.productos = nuevos;
        notifyDataSetChanged();
    }

    public void setNombresPorSku(Map<String, String> nombres) {
        this.nombresPorSku = nombres;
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
        if (!producto.isActivo()) {
            mostrarInactivo(holder, producto, context);
            return;
        }
        boolean agotado = producto.getStockAlmacen() <= 0;

        ((CardView) holder.itemView).setCardBackgroundColor(ContextCompat.getColor(context,
                agotado ? R.color.fondo_producto_agotado : R.color.superficie));
        holder.txtNombre.setTextColor(ContextCompat.getColor(context,
                agotado ? R.color.gris_texto_secundario : R.color.negro_texto));

        holder.txtNombre.setText(CodigoProducto.conNombre(context, producto.getNombre(), producto.getSku()));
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

    /** Fila de un producto dado de baja: dice si fue fusionado (con cuál) o eliminado. */
    private void mostrarInactivo(ViewHolder holder, ProductoInventario producto, Context context) {
        ((CardView) holder.itemView).setCardBackgroundColor(ContextCompat.getColor(context, R.color.fondo_producto_agotado));
        holder.txtNombre.setTextColor(ContextCompat.getColor(context, R.color.gris_texto_secundario));
        holder.txtNombre.setText(producto.getNombre());
        holder.txtPrecio.setText(context.getString(R.string.duplicado_codigo, producto.getSku()));
        holder.txtPrecio.setTextColor(ContextCompat.getColor(context, R.color.gris_texto_secundario));

        String fusionadoEn = producto.getFusionadoEn();
        if (fusionadoEn != null) {
            String nombre = nombresPorSku.get(fusionadoEn);
            holder.txtStock.setText(nombre != null
                    ? context.getString(R.string.estado_fusionado, nombre, fusionadoEn)
                    : context.getString(R.string.estado_fusionado_codigo, fusionadoEn));
        } else {
            holder.txtStock.setText(R.string.estado_eliminado);
        }
        holder.txtStock.setTextColor(ContextCompat.getColor(context, R.color.rojo_texto));

        holder.btnMenu.setOnClickListener(v -> {
            PopupMenu menu = new PopupMenu(v.getContext(), v);
            menu.getMenu().add(0, 1, 0, R.string.reactivar);
            menu.setOnMenuItemClickListener(item -> {
                listener.onReactivar(producto);
                return true;
            });
            menu.show();
        });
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
            if (id == R.id.accion_ver_movimientos) { listener.onVerMovimientos(producto); return true; }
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
