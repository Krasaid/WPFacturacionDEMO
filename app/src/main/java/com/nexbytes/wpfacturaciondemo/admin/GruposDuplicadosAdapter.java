package com.nexbytes.wpfacturaciondemo.admin;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.inventario.FichaDuplicado;
import com.nexbytes.wpfacturaciondemo.inventario.GrupoDuplicados;
import com.nexbytes.wpfacturaciondemo.inventario.ProductoInventario;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Grupos de posibles duplicados; en cada uno el admin elige qué producto se queda. */
public class GruposDuplicadosAdapter extends RecyclerView.Adapter<GruposDuplicadosAdapter.ViewHolder> {

    public interface AccionesListener {
        /** Pasar las unidades de {@code duplicado} a {@code seQueda} y dejar el duplicado inactivo. */
        void onFusionar(FichaDuplicado seQueda, FichaDuplicado duplicado);
        /** Dar de baja un duplicado sin unidades (si tiene, hay que fusionarlo). */
        void onEliminar(FichaDuplicado duplicado);
        /** Marcar el grupo como productos distintos para que no vuelva a aparecer. */
        void onNoSonElMismo(GrupoDuplicados grupo);
        /** Deshacer "No son el mismo" (solo en el modo Descartados). */
        void onVolverARevisar(GrupoDuplicados grupo);
    }

    private final AccionesListener listener;
    private List<GrupoDuplicados> grupos = new ArrayList<>();
    /** clave del grupo -> sku elegido para quedarse (por defecto, el sugerido). */
    private final Map<String, String> seQueda = new HashMap<>();
    /** Grupos marcados como "no son el mismo": solo se muestran y se pueden volver a revisar. */
    private boolean modoDescartados;

    public GruposDuplicadosAdapter(AccionesListener listener) {
        this.listener = listener;
    }

    public void setModoDescartados(boolean descartados) {
        this.modoDescartados = descartados;
    }

    public void actualizar(List<GrupoDuplicados> nuevos) {
        this.grupos = nuevos;
        for (GrupoDuplicados g : nuevos) {
            if (!seQueda.containsKey(g.getClave())) {
                seQueda.put(g.getClave(), g.getFichas().get(g.getIndiceSugerido()).getProducto().getSku());
            }
        }
        notifyDataSetChanged();
    }

    /** Sku elegido para quedarse en el grupo. */
    public String getSeQueda(GrupoDuplicados grupo) {
        return seQueda.get(grupo.getClave());
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_grupo_duplicados, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        GrupoDuplicados grupo = grupos.get(position);
        Context ctx = holder.itemView.getContext();

        holder.txtTipo.setText(modoDescartados ? R.string.duplicado_grupo_descartado
                : grupo.isPosible() ? R.string.duplicado_grupo_posible : R.string.duplicado_grupo_mismo_nombre);

        holder.contenedor.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(ctx);
        String elegido = seQueda.get(grupo.getClave());
        FichaDuplicado fichaSeQueda = null;
        for (FichaDuplicado f : grupo.getFichas()) {
            if (f.getProducto().getSku().equals(elegido)) fichaSeQueda = f;
        }
        FichaDuplicado destino = fichaSeQueda;

        for (int i = 0; i < grupo.getFichas().size(); i++) {
            FichaDuplicado ficha = grupo.getFichas().get(i);
            ProductoInventario p = ficha.getProducto();
            View fila = inflater.inflate(R.layout.item_ficha_duplicado, holder.contenedor, false);

            fila.findViewById(R.id.divisor_ficha).setVisibility(i == 0 ? View.GONE : View.VISIBLE);
            fila.findViewById(R.id.txt_sugerido).setVisibility(
                    !modoDescartados && i == grupo.getIndiceSugerido() ? View.VISIBLE : View.GONE);

            RadioButton radio = fila.findViewById(R.id.radio_se_queda);
            radio.setVisibility(modoDescartados ? View.GONE : View.VISIBLE);
            radio.setChecked(p.getSku().equals(elegido));
            radio.setOnClickListener(v -> {
                seQueda.put(grupo.getClave(), p.getSku());
                int pos = holder.getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION) notifyItemChanged(pos);
            });

            // Nombre y código tal cual están guardados: no se normalizan para mostrar
            ((TextView) fila.findViewById(R.id.txt_nombre_ficha)).setText(
                    p.getNombre() != null ? p.getNombre() : ctx.getString(R.string.duplicado_sin_nombre));
            ((TextView) fila.findViewById(R.id.txt_codigo_ficha)).setText(
                    ctx.getString(R.string.duplicado_codigo, p.getSku()));
            ((TextView) fila.findViewById(R.id.txt_precios_ficha)).setText(
                    ctx.getString(R.string.duplicado_precios, p.getPrecioBase(), p.getPrecioCompra()));
            ((TextView) fila.findViewById(R.id.txt_bodega_ficha)).setText(
                    ctx.getString(R.string.duplicado_bodega, p.getStockAlmacen()));
            ((TextView) fila.findViewById(R.id.txt_carritos_ficha)).setText(textoCarritos(ctx, ficha));
            ((TextView) fila.findViewById(R.id.txt_ventas_ficha)).setText(textoVentas(ctx, ficha));

            TextView txtCatalogo = fila.findViewById(R.id.txt_catalogo_ficha);
            Boolean enCatalogo = ficha.getEnCatalogo();
            txtCatalogo.setText(enCatalogo == null ? R.string.duplicado_catalogo_desconocido
                    : enCatalogo ? R.string.duplicado_en_catalogo : R.string.duplicado_no_catalogo);
            txtCatalogo.setTextColor(ContextCompat.getColor(ctx,
                    Boolean.TRUE.equals(enCatalogo) ? R.color.rojo_texto : R.color.gris_texto_secundario));

            // Las acciones van en los productos que NO se quedan
            boolean esElQueSeQueda = p.getSku().equals(elegido);
            fila.findViewById(R.id.acciones_ficha).setVisibility(
                    modoDescartados || esElQueSeQueda || destino == null ? View.GONE : View.VISIBLE);
            fila.findViewById(R.id.btn_fusionar).setOnClickListener(v -> listener.onFusionar(destino, ficha));

            // Con unidades se ve apagado; al tocarlo se explica que hay que fusionar
            View btnEliminar = fila.findViewById(R.id.btn_eliminar_duplicado);
            btnEliminar.setAlpha(ficha.getStockTotal() > 0 ? 0.5f : 1f);
            btnEliminar.setOnClickListener(v -> listener.onEliminar(ficha));

            holder.contenedor.addView(fila);
        }

        holder.btnNoSonElMismo.setText(modoDescartados
                ? R.string.duplicado_volver_a_revisar : R.string.duplicado_no_son_el_mismo);
        holder.btnNoSonElMismo.setOnClickListener(v -> {
            if (modoDescartados) listener.onVolverARevisar(grupo);
            else listener.onNoSonElMismo(grupo);
        });
    }

    private static String textoCarritos(Context ctx, FichaDuplicado ficha) {
        List<String> partes = new ArrayList<>();
        for (FichaDuplicado.EnCarrito c : ficha.getCarritos()) {
            partes.add(ctx.getString(R.string.duplicado_carrito_unidades, c.getNombreCarrito(), c.getUnidades()));
        }
        if (partes.isEmpty()) return ctx.getString(R.string.duplicado_sin_carritos);
        return ctx.getString(R.string.duplicado_carritos, android.text.TextUtils.join(", ", partes));
    }

    private static String textoVentas(Context ctx, FichaDuplicado ficha) {
        if (ficha.getVentas() < 0) return ctx.getString(R.string.duplicado_ventas_desconocidas);
        return ctx.getString(R.string.duplicado_ventas, ficha.getVentas());
    }

    @Override
    public int getItemCount() { return grupos.size(); }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView txtTipo;
        final LinearLayout contenedor;
        final com.google.android.material.button.MaterialButton btnNoSonElMismo;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            txtTipo = itemView.findViewById(R.id.txt_tipo_grupo);
            contenedor = itemView.findViewById(R.id.contenedor_fichas);
            btnNoSonElMismo = itemView.findViewById(R.id.btn_no_son_el_mismo);
        }
    }
}
