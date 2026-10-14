package com.nexbytes.wpfacturaciondemo.admin;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.catalogo.FilaCatalogo;
import com.nexbytes.wpfacturaciondemo.catalogo.ProductoPublico;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Presentacion local de filas; no conoce Firebase ni ejecuta acciones comerciales. */
public class CatalogoPublicoAdapter extends RecyclerView.Adapter<CatalogoPublicoAdapter.ViewHolder> {
    public interface OnSeleccionProducto { void onSeleccion(String idOriginal); }
    public interface OnDespublicarProducto { void onDespublicar(String idOriginal, String nombre); }
    private final OnSeleccionProducto seleccion;
    private OnDespublicarProducto despublicar;
    private List<FilaCatalogo> filas = Collections.emptyList();
    private Set<String> conCambiosSinPublicar = Collections.emptySet();

    public CatalogoPublicoAdapter() { this(null); }
    public CatalogoPublicoAdapter(OnSeleccionProducto seleccion) { this.seleccion = seleccion; }

    public void setOnDespublicar(OnDespublicarProducto despublicar) { this.despublicar = despublicar; }

    public void actualizar(List<FilaCatalogo> nuevas) { actualizar(nuevas, Collections.emptySet()); }

    /** @param conCambios IDs publicados o no publicados cuya preparacion local difiere de catalogo_publico. */
    public void actualizar(List<FilaCatalogo> nuevas, Set<String> conCambios) {
        filas = Collections.unmodifiableList(new ArrayList<>(nuevas));
        conCambiosSinPublicar = Collections.unmodifiableSet(new HashSet<>(conCambios));
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_producto_catalogo_publico, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        FilaCatalogo fila = filas.get(position);
        holder.itemView.setOnClickListener(seleccion == null ? null : v -> {
            int actual = holder.getBindingAdapterPosition();
            if (actual != RecyclerView.NO_POSITION && actual < filas.size()) {
                seleccion.onSeleccion(filas.get(actual).getMaestro().getId());
            }
        });
        holder.itemView.setFocusable(seleccion != null);
        ProductoPublico publico = fila.getPublico();
        Context context = holder.itemView.getContext();
        holder.id.setText(context.getString(R.string.catalogo_web_id, fila.getMaestro().getId()));
        holder.nombre.setText(publico != null ? publico.getNombre() : fila.getMaestro().getNombre());

        int estado;
        switch (fila.getEstado()) {
            case SIN_PREPARAR: estado = R.string.catalogo_web_sin_preparar; break;
            case PREPARADO: estado = R.string.catalogo_web_estado_preparado; break;
            case PUBLICADO: estado = R.string.catalogo_web_estado_publicado; break;
            case CON_ERROR: estado = R.string.catalogo_web_estado_con_error; break;
            default: estado = R.string.catalogo_web_no_verificable; break;
        }
        holder.estado.setText(context.getString(R.string.catalogo_web_estado, context.getString(estado)));

        mostrarOpcional(holder.categoria, publico == null ? null : publico.getCategoria(),
                R.string.catalogo_web_categoria);
        mostrarOpcional(holder.marca, publico == null ? null : publico.getMarca(),
                R.string.catalogo_web_marca);
        mostrarOpcional(holder.disponibilidad, publico == null ? null : publico.getDisponibilidad(),
                R.string.catalogo_web_disponibilidad);
        mostrarOpcional(holder.disponibilidad, publico == null ? null : publico.getDisponibilidad(),
                R.string.catalogo_web_disponibilidad);
        boolean estadoPublicable = fila.getEstado() == FilaCatalogo.Estado.PUBLICADO
                || fila.getEstado() == FilaCatalogo.Estado.PREPARADO;
        boolean sinPublicar = estadoPublicable && conCambiosSinPublicar.contains(fila.getMaestro().getId());
        holder.estadoLocal.setText(sinPublicar ? context.getString(R.string.catalogo_web_cambios_sin_publicar) : "");
        holder.estadoLocal.setVisibility(sinPublicar ? View.VISIBLE : View.GONE);
        boolean conError = fila.getEstado() == FilaCatalogo.Estado.CON_ERROR;
        holder.error.setText(conError ? context.getString(R.string.catalogo_web_item_error,
                String.join("; ", fila.getErrores())) : "");
        holder.error.setVisibility(conError ? View.VISIBLE : View.GONE);
        // Un producto publicado se puede editar o despublicar sin salir de la lista.
        boolean accionable = seleccion != null && despublicar != null && fila.getEstado() == FilaCatalogo.Estado.PUBLICADO;
        // Con error solo se ofrece Editar: republicar corrige el documento.
        boolean soloEditar = seleccion != null && conError;
        holder.acciones.setVisibility(accionable || soloEditar ? View.VISIBLE : View.GONE);
        holder.despublicarBoton.setVisibility(soloEditar ? View.GONE : View.VISIBLE);
        if (soloEditar) holder.editar.setOnClickListener(v -> holder.itemView.performClick());
        if (accionable) {
            holder.editar.setOnClickListener(v -> holder.itemView.performClick());
            holder.despublicarBoton.setOnClickListener(v -> {
                int actual = holder.getBindingAdapterPosition();
                if (actual != RecyclerView.NO_POSITION && actual < filas.size()) {
                    FilaCatalogo f = filas.get(actual);
                    ProductoPublico pub = f.getPublico();
                    despublicar.onDespublicar(f.getMaestro().getId(), pub != null ? pub.getNombre() : f.getMaestro().getNombre());
                }
            });
        }
        if (holder.destacado != null) {
            holder.destacado.setVisibility(publico != null && publico.isDestacado() ? View.VISIBLE : View.GONE);
        }
    }

    private void mostrarOpcional(TextView view, String valor, int etiqueta) {
        boolean presente = valor != null && !valor.trim().isEmpty();
        view.setText(presente ? view.getContext().getString(etiqueta, valor) : "");
        view.setVisibility(presente ? View.VISIBLE : View.GONE);
    }

    @Override
    public int getItemCount() { return filas.size(); }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView id, nombre, estado, categoria, marca, disponibilidad, fotos;
        final TextView destacado, estadoLocal, error;
        final View acciones;
        final Button editar, despublicarBoton;

        public ViewHolder(@NonNull View view) {
            super(view);
            id = view.findViewById(R.id.catalogo_web_item_id);
            nombre = view.findViewById(R.id.catalogo_web_item_nombre);
            estado = view.findViewById(R.id.catalogo_web_item_estado);
            estadoLocal = view.findViewById(R.id.catalogo_web_item_estado_local);
            categoria = view.findViewById(R.id.catalogo_web_item_categoria);
            marca = view.findViewById(R.id.catalogo_web_item_marca);
            disponibilidad = view.findViewById(R.id.catalogo_web_item_disponibilidad);
            destacado = view.findViewById(R.id.catalogo_web_item_destacado);
            fotos = view.findViewById(R.id.catalogo_web_item_fotos);
            error = view.findViewById(R.id.catalogo_web_item_error);
            acciones = view.findViewById(R.id.catalogo_web_item_acciones);
            editar = view.findViewById(R.id.catalogo_web_item_editar);
            despublicarBoton = view.findViewById(R.id.catalogo_web_item_despublicar);
        }
    }

    /** Logica Java independiente de vistas, comprobable con pruebas JVM sin red. */
    public static final class FiltradoLocal {
        public enum Filtro { TODOS, SIN_PREPARAR, PREPARADOS, PUBLICADOS }

        private FiltradoLocal() { }

        public static Resultado aplicar(List<FilaCatalogo> origen, String busqueda, Filtro filtro) {
            String texto = busqueda == null ? "" : busqueda;
            String nombreBuscado = normalizarNombre(texto);
            List<FilaCatalogo> visibles = new ArrayList<>();
            for (FilaCatalogo fila : origen) {
                ProductoPublico publico = fila.getPublico();
                // El ID solo se compara como texto: no se recorta ni se eliminan ceros.
                boolean coincideBusqueda = nombreBuscado.isEmpty()
                        || texto.equalsIgnoreCase(fila.getMaestro().getId())
                        || normalizarNombre(fila.getMaestro().getNombre()).contains(nombreBuscado)
                        || (publico != null && normalizarNombre(publico.getNombre()).contains(nombreBuscado));
                boolean coincideEstado = filtro == Filtro.TODOS
                        || (filtro == Filtro.SIN_PREPARAR && fila.getEstado() == FilaCatalogo.Estado.SIN_PREPARAR)
                        || (filtro == Filtro.PREPARADOS && fila.getEstado() == FilaCatalogo.Estado.PREPARADO)
                        || (filtro == Filtro.PUBLICADOS && fila.getEstado() == FilaCatalogo.Estado.PUBLICADO);
                if (coincideBusqueda && coincideEstado) visibles.add(fila);
            }
            return new Resultado(visibles, origen.size());
        }

        private static String normalizarNombre(String nombre) {
            if (nombre == null) return "";
            return Normalizer.normalize(nombre, Normalizer.Form.NFD)
                    .replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT).trim();
        }

        public static final class Resultado {
            private final List<FilaCatalogo> filas;
            private final int total;

            private Resultado(List<FilaCatalogo> filas, int total) {
                this.filas = Collections.unmodifiableList(new ArrayList<>(filas));
                this.total = total;
            }

            public List<FilaCatalogo> getFilas() { return filas; }
            public int getVisibles() { return filas.size(); }
            public int getTotal() { return total; }
            public boolean sinResultados() { return filas.isEmpty(); }
        }
    }
}
