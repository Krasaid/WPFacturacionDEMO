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
import java.util.Date;
import java.util.List;
import java.util.TimeZone;

/**
 * Filas de la bitácora agrupadas por día ("Hoy", "Ayer", "jueves 6 de noviembre") y, al final,
 * "Cargar más" mientras queden páginas. Cada fila es una frase ("Juan vendió 2 · Raqueta") con
 * "quedaban 9, quedan 7" debajo, y la hora y la cantidad con signo a la derecha.
 */
public class BitacoraAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    public interface Acciones {
        void onTocar(RegistroBitacora registro);
        void onCargarMas();
    }

    private static final int FILA = 0;
    private static final int MAS = 1;
    private static final int DIA = 2;

    private final List<RegistroBitacora> registros = new ArrayList<>();
    /** Lo que se muestra: un RegistroBitacora o un Date (encabezado de ese día). */
    private final List<Object> elementos = new ArrayList<>();
    private final Acciones acciones;
    private BitacoraRepository.Catalogos catalogos = new BitacoraRepository.Catalogos();
    private boolean mostrarLugar = true;
    private boolean hayMas;
    private boolean cargando;

    public BitacoraAdapter(Acciones acciones) {
        this.acciones = acciones;
    }

    /** {@code mostrarLugar}: false si el filtro ya es un solo lugar (la bodega o un carrito). */
    public void reiniciar(BitacoraRepository.Catalogos catalogos, boolean mostrarLugar) {
        this.catalogos = catalogos;
        this.mostrarLugar = mostrarLugar;
        registros.clear();
        elementos.clear();
        hayMas = false;
        cargando = false;
        notifyDataSetChanged();
    }

    public void agregar(List<RegistroBitacora> nuevos, boolean hayMas) {
        int antes = getItemCount();
        boolean habiaPie = this.hayMas;
        TimeZone zona = TimeZone.getDefault();
        int ultimoDia = registros.isEmpty() ? Integer.MIN_VALUE
                : DiasBitacora.dia(registros.get(registros.size() - 1).getFecha(), zona);
        int inicio = elementos.size();
        for (RegistroBitacora r : nuevos) {
            int dia = DiasBitacora.dia(r.getFecha(), zona);
            if (dia != ultimoDia && r.getFecha() != null) elementos.add(r.getFecha());
            ultimoDia = dia;
            elementos.add(r);
        }
        registros.addAll(nuevos);
        this.hayMas = hayMas;
        this.cargando = false;
        if (habiaPie) notifyItemRemoved(antes - 1);
        notifyItemRangeInserted(inicio, elementos.size() - inicio + (hayMas ? 1 : 0));
    }

    public void setCargando(boolean cargando) {
        this.cargando = cargando;
        if (hayMas) notifyItemChanged(elementos.size());
    }

    public int getCantidadRegistros() { return registros.size(); }

    public RegistroBitacora getRegistro(int posicion) { return registros.get(posicion); }

    @Override
    public int getItemViewType(int position) {
        if (position >= elementos.size()) return MAS;
        return elementos.get(position) instanceof Date ? DIA : FILA;
    }

    @Override
    public int getItemCount() {
        return elementos.size() + (hayMas ? 1 : 0);
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == MAS) return new Mas(inflater.inflate(R.layout.item_bitacora_mas, parent, false));
        if (viewType == DIA) return new Dia(inflater.inflate(R.layout.item_bitacora_dia, parent, false));
        return new Fila(inflater.inflate(R.layout.item_bitacora, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        Context ctx = holder.itemView.getContext();
        if (holder instanceof Mas) {
            Mas m = (Mas) holder;
            m.boton.setVisibility(cargando ? View.INVISIBLE : View.VISIBLE);
            m.progreso.setVisibility(cargando ? View.VISIBLE : View.GONE);
            m.boton.setOnClickListener(v -> acciones.onCargarMas());
            return;
        }
        if (holder instanceof Dia) {
            ((Dia) holder).texto.setText(DiasBitacora.etiqueta((Date) elementos.get(position), new Date(),
                    TimeZone.getDefault(), ctx.getString(R.string.bitacora_dia_hoy), ctx.getString(R.string.bitacora_dia_ayer)));
            return;
        }
        Fila f = (Fila) holder;
        RegistroBitacora r = (RegistroBitacora) elementos.get(position);
        boolean bajaGrande = FiltroBitacora.esBajaGrande(r);
        long variacion = r.variacion();

        f.frase.setText(TextoBitacora.frase(ctx, r, catalogos));
        f.frase.setTextColor(ContextCompat.getColor(ctx, bajaGrande ? R.color.rojo_texto : R.color.negro_texto));
        f.quedan.setText(TextoBitacora.quedan(ctx, r, catalogos, mostrarLugar));
        f.hora.setText(DiasBitacora.hora(r.getFecha(), TimeZone.getDefault()));
        f.cantidad.setText(variacion == 0 ? "0" : ctx.getString(R.string.bitacora_cantidad, variacion));
        f.cantidad.setTextColor(ContextCompat.getColor(ctx,
                variacion < 0 ? R.color.rojo_texto : variacion > 0 ? R.color.verde_ok : R.color.gris_texto_secundario));
        f.itemView.setBackgroundColor(bajaGrande ? ContextCompat.getColor(ctx, R.color.fondo_no_cuadra) : 0);
        f.itemView.setOnClickListener(v -> acciones.onTocar(r));
    }

    static final class Fila extends RecyclerView.ViewHolder {
        final TextView frase, quedan, hora, cantidad;

        Fila(View v) {
            super(v);
            frase = v.findViewById(R.id.txt_frase_bitacora);
            quedan = v.findViewById(R.id.txt_quedan_bitacora);
            hora = v.findViewById(R.id.txt_hora_bitacora);
            cantidad = v.findViewById(R.id.txt_cantidad_bitacora);
        }
    }

    static final class Dia extends RecyclerView.ViewHolder {
        final TextView texto;

        Dia(View v) {
            super(v);
            texto = (TextView) v;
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
