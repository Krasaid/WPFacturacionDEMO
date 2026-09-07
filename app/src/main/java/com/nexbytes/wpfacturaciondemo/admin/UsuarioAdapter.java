package com.nexbytes.wpfacturaciondemo.admin;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.PopupMenu;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.nexbytes.wpfacturaciondemo.R;

import java.util.List;

public class UsuarioAdapter extends RecyclerView.Adapter<UsuarioAdapter.ViewHolder> {

    public interface OnUsuarioAccionListener {
        void onEditarUsuario(Usuario usuario);
        void onCambiarEstado(Usuario usuario);
    }

    private List<Usuario> usuarios;
    private final OnUsuarioAccionListener listener;

    public UsuarioAdapter(List<Usuario> usuarios, OnUsuarioAccionListener listener) {
        this.usuarios = usuarios;
        this.listener = listener;
    }

    public void actualizar(List<Usuario> nuevos) {
        this.usuarios = nuevos;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_usuario, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Usuario u = usuarios.get(position);
        Context context = holder.itemView.getContext();

        holder.txtNombre.setText(u.getNombre() != null ? u.getNombre() : "Sin nombre");
        holder.txtDetalle.setText(u.getIdentificador() + " • " + u.getRol());

        if (u.isActivo()) {
            holder.txtEstado.setText(R.string.estado_activo);
            holder.txtEstado.setTextColor(ContextCompat.getColor(context, android.R.color.holo_green_dark));
        } else {
            holder.txtEstado.setText(R.string.estado_inactivo);
            holder.txtEstado.setTextColor(ContextCompat.getColor(context, R.color.rojo_wp));
        }

        if (u.esAdmin()) {
            holder.txtCarrito.setVisibility(View.GONE);
        } else {
            holder.txtCarrito.setVisibility(View.VISIBLE);
            String cId = u.getCarritoActivoId();
            holder.txtCarrito.setText(cId != null && !cId.isEmpty() ? "Carrito: " + cId : "Sin carrito");
        }

        holder.btnMenu.setOnClickListener(v -> mostrarMenu(v, u));
    }

    private void mostrarMenu(View anchor, Usuario usuario) {
        PopupMenu menu = new PopupMenu(anchor.getContext(), anchor);
        menu.getMenu().add(0, 1, 0, R.string.editar);
        menu.getMenu().add(0, 2, 1, usuario.isActivo() ? R.string.desactivar_usuario : R.string.activar_usuario);

        menu.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == 1 && listener != null) { listener.onEditarUsuario(usuario); return true; }
            if (id == 2 && listener != null) { listener.onCambiarEstado(usuario); return true; }
            return false;
        });
        menu.show();
    }

    @Override
    public int getItemCount() { return usuarios.size(); }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView txtNombre, txtDetalle, txtEstado, txtCarrito;
        ImageButton btnMenu;
        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            txtNombre = itemView.findViewById(R.id.txt_nombre_usuario_item);
            txtDetalle = itemView.findViewById(R.id.txt_detalle_usuario_item);
            txtEstado = itemView.findViewById(R.id.txt_estado_usuario_item);
            txtCarrito = itemView.findViewById(R.id.txt_carrito_usuario_item);
            btnMenu = itemView.findViewById(R.id.btn_menu_usuario);
        }
    }
}