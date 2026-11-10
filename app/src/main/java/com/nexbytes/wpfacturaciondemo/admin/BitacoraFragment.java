package com.nexbytes.wpfacturaciondemo.admin;

import android.app.DatePickerDialog;
import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.chip.Chip;
import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.inventario.BitacoraRepository;
import com.nexbytes.wpfacturaciondemo.inventario.FiltroBitacora;
import com.nexbytes.wpfacturaciondemo.inventario.MezclaPaginada;
import com.nexbytes.wpfacturaciondemo.inventario.RegistroBitacora;
import com.nexbytes.wpfacturaciondemo.inventario.VerificadorBitacora;
import com.nexbytes.wpfacturaciondemo.util.Config;
import com.nexbytes.wpfacturaciondemo.util.EstadoListaHelper;
import com.nexbytes.wpfacturaciondemo.util.TextoFallo;
import com.nexbytes.wpfacturaciondemo.vendedor.DetalleFacturaDialogFragment;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;

/**
 * Bitácora de stock (solo ADMIN): movimientos de la bodega y de los carritos, del más reciente al más
 * antiguo, con filtros, detalle y "Verificar inventario". Solo lectura.
 */
public class BitacoraFragment extends Fragment implements BitacoraAdapter.Acciones {

    private static final String ARG_PRODUCTO = "producto_id";
    private static final String ARG_CARRITO = "carrito_id";

    /** La bitácora de los últimos 7 días, filtrada por un producto o un carrito si se indican. */
    public static BitacoraFragment newInstance(@Nullable String productoId, @Nullable String carritoId) {
        BitacoraFragment f = new BitacoraFragment();
        Bundle args = new Bundle();
        args.putString(ARG_PRODUCTO, productoId);
        args.putString(ARG_CARRITO, carritoId);
        f.setArguments(args);
        return f;
    }

    private final BitacoraRepository repository = new BitacoraRepository();
    private BitacoraAdapter adapter;
    private EstadoListaHelper estado;
    private TextView txtResumen;
    private Chip chipBajas;
    private Chip chipFiltros;

    @Nullable private BitacoraRepository.Catalogos catalogos;
    private FiltroBitacora filtro = FiltroBitacora.porDefecto(new Date());
    @Nullable private BitacoraRepository.Consulta consulta;
    /** Cambia con cada consulta: descarta respuestas de una consulta ya reemplazada. */
    private int generacion;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_bitacora, container, false);
        if (savedInstanceState == null && getArguments() != null) {
            String producto = getArguments().getString(ARG_PRODUCTO);
            String carrito = getArguments().getString(ARG_CARRITO);
            FiltroBitacora base = FiltroBitacora.porDefecto(new Date());
            filtro = new FiltroBitacora(producto,
                    carrito != null ? FiltroBitacora.Lugar.CARRITO : FiltroBitacora.Lugar.TODOS, carrito,
                    null, null, base.desde, null, false);
        }
        RecyclerView recycler = view.findViewById(R.id.recycler_bitacora);
        recycler.setLayoutManager(new LinearLayoutManager(getContext()));
        adapter = new BitacoraAdapter(this);
        recycler.setAdapter(adapter);
        estado = new EstadoListaHelper(view, recycler);
        txtResumen = view.findViewById(R.id.txt_resumen_filtros);
        chipBajas = view.findViewById(R.id.chip_bajas_grandes);
        chipBajas.setText(getString(R.string.bitacora_bajas_chip, FiltroBitacora.BAJA_GRANDE));
        chipFiltros = view.findViewById(R.id.chip_filtros_bitacora);
        chipFiltros.setOnClickListener(v -> mostrarFiltros());
        view.findViewById(R.id.btn_info_bitacora).setOnClickListener(v -> new AlertDialog.Builder(requireContext())
                .setMessage(R.string.bitacora_inmutable)
                .setPositiveButton(R.string.cerrar, null)
                .show());
        chipBajas.setOnCheckedChangeListener((c, activo) -> {
            if (activo == filtro.soloBajasGrandes) return;
            filtro = filtro.conBajasGrandes(activo);
            nuevaConsulta();
        });
        view.findViewById(R.id.btn_verificar_bitacora).setOnClickListener(v -> elegirVerificacion());
        cargarCatalogos();
        return view;
    }

    private void cargarCatalogos() {
        estado.mostrarCargando();
        int mia = ++generacion;
        repository.cargarCatalogos(new BitacoraRepository.CatalogosCallback() {
            @Override public void onExito(BitacoraRepository.Catalogos c) {
                if (!isAdded() || mia != generacion) return;
                catalogos = c;
                nuevaConsulta();
            }
            @Override public void onError(Exception e) {
                if (!isAdded() || mia != generacion) return;
                estado.mostrarError(TextoFallo.deCarga(requireContext(), e, R.string.bitacora_error_carga),
                        BitacoraFragment.this::cargarCatalogos);
            }
        });
    }

    private void nuevaConsulta() {
        if (catalogos == null) return;
        txtResumen.setText(resumen());
        int activos = filtrosActivos();
        chipFiltros.setText(activos > 0 ? getString(R.string.bitacora_filtros_activos, activos)
                : getString(R.string.bitacora_filtros));
        adapter.reiniciar(catalogos, filtro.lugar == FiltroBitacora.Lugar.TODOS);
        consulta = repository.consultar(filtro);
        estado.mostrarCargando();
        cargarPagina();
    }

    private void cargarPagina() {
        BitacoraRepository.Consulta actual = consulta;
        if (actual == null) return;
        int mia = ++generacion;
        adapter.setCargando(true);
        actual.siguiente(new MezclaPaginada.Respuesta<RegistroBitacora>() {
            @Override public void onPagina(List<RegistroBitacora> elementos, boolean hayMas) {
                if (!isAdded() || mia != generacion) return;
                adapter.agregar(elementos, hayMas);
                if (adapter.getCantidadRegistros() == 0) estado.mostrarVacio(R.string.bitacora_vacia, R.drawable.ic_historial);
                else estado.mostrarContenido();
            }
            @Override public void onError(Exception e) {
                if (!isAdded() || mia != generacion) return;
                if (Config.DEBUG) android.util.Log.e("WP_BITACORA", "Error al cargar la bitácora", e);
                adapter.setCargando(false);
                String mensaje = TextoFallo.deCarga(requireContext(), e, R.string.bitacora_error_carga);
                if (adapter.getCantidadRegistros() == 0) {
                    estado.mostrarError(mensaje, BitacoraFragment.this::nuevaConsulta);
                } else {
                    Toast.makeText(requireContext(), mensaje, Toast.LENGTH_LONG).show();
                }
            }
        });
    }

    @Override
    public void onCargarMas() {
        cargarPagina();
    }

    /** Filtros distintos de los de por defecto (sin contar "bajas grandes", que tiene su chip). */
    private int filtrosActivos() {
        int n = 0;
        if (filtro.productoId != null) n++;
        if (filtro.lugar != FiltroBitacora.Lugar.TODOS) n++;
        if (filtro.uid != null) n++;
        if (filtro.tipo != null) n++;
        if (filtro.hasta != null || !filtro.desde.equals(FiltroBitacora.porDefecto(new Date()).desde)) n++;
        return n;
    }

    private String resumen() {
        Context ctx = requireContext();
        List<String> partes = new ArrayList<>();
        String hasta = filtro.hasta != null
                ? TextoBitacora.fecha(new Date(filtro.hasta.getTime() - 1)) : getString(R.string.bitacora_resumen_hoy);
        partes.add(getString(R.string.bitacora_resumen_fechas, TextoBitacora.fecha(filtro.desde), hasta));
        if (filtro.lugar == FiltroBitacora.Lugar.BODEGA) partes.add(getString(R.string.bitacora_bodega));
        else if (filtro.lugar == FiltroBitacora.Lugar.CARRITO) partes.add(catalogos.nombreCarrito(filtro.carritoId));
        if (filtro.productoId != null) partes.add(TextoBitacora.productoPlano(ctx, filtro.productoId, catalogos));
        if (filtro.uid != null) {
            String nombre = catalogos.usuarios.get(filtro.uid);
            partes.add(nombre != null ? nombre : filtro.uid);
        }
        if (filtro.tipo != null) partes.add(TextoBitacora.tipo(ctx, filtro.tipo));
        return String.join(" · ", partes);
    }

    // ---------------------------------------------------------------- filtros

    private void mostrarFiltros() {
        if (catalogos == null || getContext() == null) return;
        Context ctx = requireContext();
        View vista = LayoutInflater.from(ctx).inflate(R.layout.dialog_filtros_bitacora, null);

        List<String> productos = new ArrayList<>(catalogos.productos.keySet());
        productos.sort((a, b) -> catalogos.productos.get(a).compareToIgnoreCase(catalogos.productos.get(b)));
        List<CharSequence> etiquetasProducto = new ArrayList<>();
        etiquetasProducto.add(getString(R.string.bitacora_todos));
        for (String id : productos) etiquetasProducto.add(TextoBitacora.productoPlano(ctx, id, catalogos));
        Spinner spProducto = spinner(vista, R.id.spinner_producto_bitacora, etiquetasProducto,
                filtro.productoId != null ? productos.indexOf(filtro.productoId) + 1 : 0);

        List<String> carritos = new ArrayList<>(catalogos.carritos.keySet());
        List<CharSequence> etiquetasLugar = new ArrayList<>();
        etiquetasLugar.add(getString(R.string.bitacora_todos_lugares));
        etiquetasLugar.add(getString(R.string.bitacora_bodega));
        for (String id : carritos) etiquetasLugar.add(catalogos.nombreCarrito(id));
        int lugarElegido = filtro.lugar == FiltroBitacora.Lugar.BODEGA ? 1
                : filtro.lugar == FiltroBitacora.Lugar.CARRITO ? carritos.indexOf(filtro.carritoId) + 2 : 0;
        Spinner spLugar = spinner(vista, R.id.spinner_lugar_bitacora, etiquetasLugar, lugarElegido);

        List<String> usuarios = new ArrayList<>(catalogos.usuarios.keySet());
        usuarios.sort((a, b) -> catalogos.usuarios.get(a).compareToIgnoreCase(catalogos.usuarios.get(b)));
        List<CharSequence> etiquetasUsuario = new ArrayList<>();
        etiquetasUsuario.add(getString(R.string.bitacora_todos));
        for (String uid : usuarios) etiquetasUsuario.add(catalogos.usuarios.get(uid));
        Spinner spUsuario = spinner(vista, R.id.spinner_usuario_bitacora, etiquetasUsuario,
                filtro.uid != null ? usuarios.indexOf(filtro.uid) + 1 : 0);

        FiltroBitacora.Tipo[] tipos = FiltroBitacora.Tipo.values();
        List<CharSequence> etiquetasTipo = new ArrayList<>();
        etiquetasTipo.add(getString(R.string.bitacora_todos));
        for (FiltroBitacora.Tipo t : tipos) etiquetasTipo.add(TextoBitacora.tipo(ctx, t));
        Spinner spTipo = spinner(vista, R.id.spinner_tipo_bitacora, etiquetasTipo,
                filtro.tipo != null ? filtro.tipo.ordinal() + 1 : 0);

        Date[] desde = {filtro.desde};
        // Hasta se elige como día incluido; el filtro guarda el inicio del día siguiente
        Date[] hasta = {filtro.hasta};
        Button btnDesde = vista.findViewById(R.id.btn_desde_bitacora);
        Button btnHasta = vista.findViewById(R.id.btn_hasta_bitacora);
        Runnable pintarFechas = () -> {
            btnDesde.setText(TextoBitacora.fecha(desde[0]));
            btnHasta.setText(hasta[0] != null ? TextoBitacora.fecha(new Date(hasta[0].getTime() - 1))
                    : getString(R.string.bitacora_filtro_sin_limite));
        };
        pintarFechas.run();
        btnDesde.setOnClickListener(v -> elegirFecha(desde[0], d -> {
            desde[0] = FiltroBitacora.inicioDelDia(d, 0);
            pintarFechas.run();
        }));
        btnHasta.setOnClickListener(v -> elegirFecha(hasta[0] != null ? new Date(hasta[0].getTime() - 1) : new Date(), d -> {
            hasta[0] = FiltroBitacora.inicioDelDia(d, 1);
            pintarFechas.run();
        }));
        vista.findViewById(R.id.btn_ultimos_7_bitacora).setOnClickListener(v -> {
            desde[0] = FiltroBitacora.porDefecto(new Date()).desde;
            hasta[0] = null;
            pintarFechas.run();
        });

        BottomSheetDialog hoja = new BottomSheetDialog(ctx);
        hoja.setContentView(vista);
        hoja.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        hoja.getBehavior().setSkipCollapsed(true);
        vista.findViewById(R.id.btn_limpiar_filtros_bitacora).setOnClickListener(v -> {
            hoja.dismiss();
            filtro = FiltroBitacora.porDefecto(new Date()).conBajasGrandes(filtro.soloBajasGrandes);
            nuevaConsulta();
        });
        vista.findViewById(R.id.btn_aplicar_filtros_bitacora).setOnClickListener(v -> {
                    hoja.dismiss();
                    int p = spProducto.getSelectedItemPosition();
                    int l = spLugar.getSelectedItemPosition();
                    int u = spUsuario.getSelectedItemPosition();
                    int t = spTipo.getSelectedItemPosition();
                    FiltroBitacora.Lugar lugar = l == 0 ? FiltroBitacora.Lugar.TODOS
                            : l == 1 ? FiltroBitacora.Lugar.BODEGA : FiltroBitacora.Lugar.CARRITO;
                    filtro = new FiltroBitacora(
                            p > 0 ? productos.get(p - 1) : null,
                            lugar,
                            l >= 2 ? carritos.get(l - 2) : null,
                            u > 0 ? usuarios.get(u - 1) : null,
                            t > 0 ? tipos[t - 1] : null,
                            desde[0], hasta[0], filtro.soloBajasGrandes);
                    nuevaConsulta();
        });
        hoja.show();
    }

    private Spinner spinner(View vista, int id, List<CharSequence> opciones, int elegida) {
        Spinner s = vista.findViewById(id);
        s.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_dropdown_item, opciones));
        s.setSelection(Math.max(0, elegida));
        return s;
    }

    private interface AlElegir { void fecha(Date d); }

    private void elegirFecha(Date inicial, AlElegir alElegir) {
        Calendar c = Calendar.getInstance();
        c.setTime(inicial);
        new DatePickerDialog(requireContext(), (picker, anio, mes, dia) -> {
            Calendar elegido = Calendar.getInstance();
            elegido.set(anio, mes, dia, 12, 0, 0);
            alElegir.fecha(elegido.getTime());
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show();
    }

    // ---------------------------------------------------------------- detalle

    @Override
    public void onTocar(RegistroBitacora r) {
        if (catalogos == null || getContext() == null) return;
        Context ctx = requireContext();
        StringBuilder texto = new StringBuilder(getString(R.string.bitacora_detalle,
                TextoBitacora.fechaHora(r.getFecha()),
                TextoBitacora.producto(ctx, r, catalogos).toString(),
                TextoBitacora.lugar(ctx, r, catalogos),
                r.variacion(), r.getAntes(), r.getDespues(),
                catalogos.nombreUsuario(r),
                TextoBitacora.version(ctx, r)));
        if (r.getOrigenId() != null) {
            texto.append('\n').append(getString(R.string.bitacora_detalle_origen,
                    TextoBitacora.productoPlano(ctx, r.getOrigenId(), catalogos)));
        }
        if (r.getRef() != null) texto.append('\n').append(getString(R.string.bitacora_detalle_ref, r.getRef()));
        texto.append('\n').append(getString(R.string.bitacora_detalle_id, r.getId()));
        String base = texto.toString();

        AlertDialog.Builder builder = new AlertDialog.Builder(ctx)
                .setTitle(getString(R.string.bitacora_detalle_titulo, TextoBitacora.tipo(ctx, r),
                        TextoBitacora.lugar(ctx, r, catalogos)))
                .setMessage(r.tieneContraparte() ? base + "\n\n" + getString(R.string.bitacora_contraparte_buscando) : base)
                .setPositiveButton(R.string.cerrar, null)
                .setNegativeButton(R.string.bitacora_verificar_producto, (d, w) -> mostrarVerificacion(r.getProductoId()));
        if (r.tieneFactura()) {
            builder.setNeutralButton(R.string.bitacora_ver_factura, (d, w) ->
                    DetalleFacturaDialogFragment.newInstance(r.getRef(), false)
                            .show(getChildFragmentManager(), "detalle_factura"));
        }
        AlertDialog dialogo = builder.show();
        if (!r.tieneContraparte()) return;

        repository.contraparte(r, new BitacoraRepository.ContraparteCallback() {
            @Override public void onResultado(@Nullable RegistroBitacora otro) {
                if (!isAdded() || !dialogo.isShowing()) return;
                String extra = otro == null
                        ? getString(R.string.bitacora_contraparte_no_existe)
                        : getString(R.string.bitacora_contraparte, TextoBitacora.lugar(ctx, otro, catalogos),
                                TextoBitacora.tipo(ctx, otro), otro.variacion(), otro.getAntes(), otro.getDespues());
                dialogo.setMessage(base + "\n\n" + extra);
            }
            @Override public void onError(Exception e) {
                if (!isAdded() || !dialogo.isShowing()) return;
                dialogo.setMessage(base + "\n\n" + getString(R.string.bitacora_contraparte_error));
            }
        });
    }

    // ---------------------------------------------------------------- verificar

    /** Con un producto en el filtro ofrece revisar solo ese; la revisión completa pide confirmación. */
    private void elegirVerificacion() {
        if (getContext() == null || catalogos == null) return;
        if (filtro.productoId == null) {
            confirmarVerificacionCompleta();
            return;
        }
        String producto = filtro.productoId;
        CharSequence[] opciones = {
                getString(R.string.bitacora_verificar_solo, TextoBitacora.productoPlano(requireContext(), producto, catalogos)),
                getString(R.string.bitacora_verificar_todo)};
        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.bitacora_elegir_verificacion)
                .setItems(opciones, (d, cual) -> {
                    if (cual == 0) mostrarVerificacion(producto);
                    else confirmarVerificacionCompleta();
                })
                .setNegativeButton(R.string.cancelar, null)
                .show();
    }

    private void confirmarVerificacionCompleta() {
        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.bitacora_verificacion_titulo)
                .setMessage(R.string.bitacora_confirmar_todo)
                .setPositiveButton(R.string.bitacora_continuar, (d, w) -> mostrarVerificacion(null))
                .setNegativeButton(R.string.cancelar, null)
                .show();
    }

    /** {@code productoId} null: todo el inventario. */
    private void mostrarVerificacion(@Nullable String productoId) {
        if (getContext() == null) return;
        Context ctx = requireContext();
        View vista = LayoutInflater.from(ctx).inflate(R.layout.dialog_verificacion_bitacora, null);
        ProgressBar progreso = vista.findViewById(R.id.progress_verificacion);
        TextView txtEstado = vista.findViewById(R.id.txt_estado_verificacion);
        RecyclerView lista = vista.findViewById(R.id.recycler_hallazgos);
        lista.setLayoutManager(new LinearLayoutManager(ctx));
        txtEstado.setText(R.string.bitacora_verificando_inicio);
        progreso.setIndeterminate(true);

        AlertDialog dialogo = new AlertDialog.Builder(ctx)
                .setTitle(productoId == null ? getString(R.string.bitacora_verificacion_titulo)
                        : getString(R.string.bitacora_verificacion_producto_titulo,
                                catalogos != null ? TextoBitacora.productoPlano(ctx, productoId, catalogos) : productoId))
                .setView(vista)
                .setPositiveButton(R.string.cerrar, null)
                .show();

        BitacoraRepository.VerificacionCallback alTerminar = new BitacoraRepository.VerificacionCallback() {
            @Override public void onAvance(String paso, @Nullable String nombre, int hechos, int total) {
                if (!isAdded() || !dialogo.isShowing()) return;
                progreso.setIndeterminate(false);
                progreso.setMax(Math.max(1, total));
                progreso.setProgress(hechos);
                String donde = "carrito".equals(paso) ? nombre : getString(R.string.bitacora_bodega)
                        + (nombre != null ? " · " + nombre : "");
                txtEstado.setText(getString(R.string.bitacora_verificando, donde, hechos + 1, total));
            }

            @Override public void onTerminado(List<VerificadorBitacora.Hallazgo> hallazgos, int lugares) {
                if (!isAdded() || !dialogo.isShowing()) return;
                progreso.setVisibility(View.GONE);
                if (catalogos == null) catalogos = new BitacoraRepository.Catalogos();
                List<VerificadorBitacora.Hallazgo> ordenados = new ArrayList<>(hallazgos);
                // Primero los errores
                ordenados.sort((a, b) -> Boolean.compare(!a.esError(), !b.esError()));
                int errores = 0;
                for (VerificadorBitacora.Hallazgo h : hallazgos) if (h.esError()) errores++;
                String resumen = getString(R.string.bitacora_verificacion_resumen, lugares, errores,
                        hallazgos.size() - errores);
                txtEstado.setText(errores == 0
                        ? getString(R.string.bitacora_verificacion_ok) + "\n" + resumen : resumen);
                txtEstado.setTextColor(ContextCompat.getColor(ctx, errores == 0 ? R.color.verde_ok : R.color.rojo_texto));
                if (!ordenados.isEmpty()) {
                    lista.setVisibility(View.VISIBLE);
                    lista.setAdapter(new HallazgosAdapter(ordenados, catalogos));
                }
            }

            @Override public void onError(Exception e) {
                if (!isAdded() || !dialogo.isShowing()) return;
                if (Config.DEBUG) android.util.Log.e("WP_BITACORA", "Error al verificar", e);
                progreso.setVisibility(View.GONE);
                txtEstado.setText(R.string.bitacora_verificacion_error);
            }
        };
        if (productoId == null) repository.verificar(ContextCompat.getMainExecutor(ctx), alTerminar);
        else repository.verificarProducto(productoId, ContextCompat.getMainExecutor(ctx), alTerminar);
    }

    private static final class HallazgosAdapter extends RecyclerView.Adapter<HallazgosAdapter.Fila> {
        private final List<VerificadorBitacora.Hallazgo> hallazgos;
        private final BitacoraRepository.Catalogos catalogos;

        HallazgosAdapter(List<VerificadorBitacora.Hallazgo> hallazgos, BitacoraRepository.Catalogos catalogos) {
            this.hallazgos = hallazgos;
            this.catalogos = catalogos;
        }

        @NonNull @Override
        public Fila onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new Fila(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_hallazgo_bitacora, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull Fila f, int position) {
            VerificadorBitacora.Hallazgo h = hallazgos.get(position);
            Context ctx = f.itemView.getContext();
            f.tipo.setText(h.esError() ? R.string.bitacora_sin_registro : R.string.bitacora_inicio_registro);
            f.tipo.setTextColor(ContextCompat.getColor(ctx, h.esError() ? R.color.rojo_texto : R.color.gris_texto_secundario));
            f.producto.setText(ctx.getString(R.string.bitacora_fila_lugar,
                    TextoBitacora.productoPlano(ctx, h.productoId, catalogos),
                    TextoBitacora.lugar(ctx, h.carritoId, catalogos)));
            if (h.esError()) {
                String previo = h.previo != null
                        ? TextoBitacora.tipo(ctx, h.previo) + " " + TextoBitacora.fechaHora(h.previo.getFecha())
                        : ctx.getString(R.string.bitacora_hallazgo_inicio_lista);
                String siguiente = h.siguiente != null
                        ? TextoBitacora.tipo(ctx, h.siguiente) + " " + TextoBitacora.fechaHora(h.siguiente.getFecha())
                        : ctx.getString(R.string.bitacora_hallazgo_ahora);
                f.valores.setText(ctx.getString(R.string.bitacora_hallazgo_valores, h.esperado, h.actual) + "\n"
                        + ctx.getString(R.string.bitacora_hallazgo_entre, previo, siguiente));
            } else {
                f.valores.setText(ctx.getString(R.string.bitacora_hallazgo_inicio, h.actual));
            }
        }

        @Override public int getItemCount() { return hallazgos.size(); }

        static final class Fila extends RecyclerView.ViewHolder {
            final TextView tipo, producto, valores;
            Fila(View v) {
                super(v);
                tipo = v.findViewById(R.id.txt_tipo_hallazgo);
                producto = v.findViewById(R.id.txt_producto_hallazgo);
                valores = v.findViewById(R.id.txt_valores_hallazgo);
            }
        }
    }
}
