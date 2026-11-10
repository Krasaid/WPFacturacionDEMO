package com.nexbytes.wpfacturaciondemo.admin;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.inventario.BitacoraRepository;
import com.nexbytes.wpfacturaciondemo.inventario.FiltroBitacora;
import com.nexbytes.wpfacturaciondemo.inventario.RegistroBitacora;

import java.util.ArrayList;
import java.util.List;

/** Filas de la bitácora y, al final, "Cargar más" mientras queden páginas. */
public class BitacoraAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    public interface Acciones {
        void onTocar(RegistroBitacora registro);
        void onCargarMas();
    }

    private static final int FILA = 0;
    private static final int MAS = 1;

    private final List<RegistroBitacora> registros = new ArrayList<>();
    private final Acciones acciones;
    private BitacoraRepository.Catalogos catalogos = new BitacoraRepository.Catalogos();
    private boolean hayMas;
    private boolean cargando;

    public BitacoraAdapter(Acciones acciones) {
        this.acciones = acciones;
    }

    public void reiniciar(BitacoraRepository.Catalogos catalogos) {
        this.catalogos = catalogos;
        registros.clear();
        hayMas = false;
        cargando = false;
        notifyDataSetChanged();
    }

    public void agregar(List<RegistroBitacora> nuevos, boolean hayMas) {
        int inicio = registros.size();
        boolean habiaPie = this.hayMas;
        registros.addAll(nuevos);
        this.hayMas = hayMas;
        this.cargando = false;
        if (habiaPie) notifyItemRemoved(inicio);
        notifyItemRangeInserted(inicio, nuevos.size() + (hayMas ? 1 : 0));
    }

    public void setCargando(boolean cargando) {
        this.cargando = cargando;
        if (hayMas) notifyItemChanged(registros.size());
    }

    public int getCantidadRegistros() { return registros.size(); }

    public RegistroBitacora getRegistro(int posicion) { return registros.get(posicion); }

    @Override
    public int getItemViewType(int position) {
        return position < registros.size() ? FILA : MAS;
    }

    @Override
    public int getItemCount() {
        return registros.size() + (hayMas ? 1 : 0);
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == MAS) return new Mas(inflater.inflate(R.layout.item_bitacora_mas, parent, false));
        return new Fila(inflater.inflate(R.layout.item_bitacora, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        if (holder instanceof Mas) {
            Mas m = (Mas) holder;
            m.boton.setVisibility(cargando ? View.INVISIBLE : View.VISIBLE);
            m.progreso.setVisibility(cargando ? View.VISIBLE : View.GONE);
            m.boton.setOnClickListener(v -> acciones.onCargarMas());
            return;
        }
        Fila f = (Fila) holder;
        RegistroBitacora r = registros.get(position);
        Context ctx = holder.itemView.getContext();
        boolean bajaGrande = FiltroBitacora.esBajaGrande(r);
        long variacion = r.variacion();

        f.tipo.setText(TextoBitacora.tipo(ctx, r));
        f.cantidad.setText(ctx.getString(R.string.bitacora_cantidad, variacion));
        f.cantidad.setTextColor(ContextCompat.getColor(ctx,
                variacion < 0 ? R.color.rojo_texto : variacion > 0 ? R.color.verde_ok : R.color.gris_texto_secundario));
        f.producto.setText(TextoBitacora.producto(ctx, r, catalogos));
        f.lugar.setText(ctx.getString(R.string.bitacora_fila_lugar, TextoBitacora.lugar(ctx, r, catalogos),
                ctx.getString(R.string.bitacora_antes_despues, r.getAntes(), r.getDespues())));
        f.quien.setText(ctx.getString(R.string.bitacora_fila_quien, TextoBitacora.fechaHora(r.getFecha()),
                catalogos.nombreUsuario(r), TextoBitacora.version(ctx, r)));
        f.tipo.setTextColor(ContextCompat.getColor(ctx, bajaGrande ? R.color.rojo_texto : R.color.negro_texto));
        f.itemView.setBackgroundColor(bajaGrande
                ? ContextCompat.getColor(ctx, R.color.fondo_no_cuadra) : 0);
        f.itemView.setOnClickListener(v -> acciones.onTocar(r));
    }

    static final class Fila extends RecyclerView.ViewHolder {
        final TextView tipo, cantidad, producto, lugar, quien;

        Fila(View v) {
            super(v);
            tipo = v.findViewById(R.id.txt_tipo_bitacora);
            cantidad = v.findViewById(R.id.txt_cantidad_bitacora);
            producto = v.findViewById(R.id.txt_producto_bitacora);
            lugar = v.findViewById(R.id.txt_lugar_bitacora);
            quien = v.findViewById(R.id.txt_quien_bitacora);
        }
    }

    static final class Mas extends RecyclerView.ViewHolder {
        final Button boton;
        final View progreso;

        Mas(View v) {
            super(v);
            boton = v.findViewById(R.id.btn_cargar_mas_bitacora);
            progreso = v.findViewById(R.id.progress_mas_bitacora);
        }
    }
}
