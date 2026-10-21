package com.nexbytes.wpfacturaciondemo.misarticulos;

import android.app.DatePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.chip.ChipGroup;
import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.SessionManager;
import com.nexbytes.wpfacturaciondemo.impresion.ImpresoraHelper;
import com.nexbytes.wpfacturaciondemo.impresion.PermisosBluetooth;
import com.nexbytes.wpfacturaciondemo.impresion.PreferenciasImpresora;
import com.nexbytes.wpfacturaciondemo.impresion.SeleccionarImpresoraActivity;
import com.nexbytes.wpfacturaciondemo.util.ErroresFirestore;
import com.nexbytes.wpfacturaciondemo.util.EstadoListaHelper;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Vendedor: artículos vendidos por producto (Día y Mes) y totales por mes (Año). Complementa el
 * corte de dinero de "Mis ventas" con lo que salió del carrito.
 */
public class MisArticulosFragment extends Fragment {

    private enum Periodo { DIA, MES, ANIO }
    /** Solo en Día: lista de más vendidos o corte de artículos del carrito. */
    private enum Vista { MAS_VENDIDOS, CORTE }

    private static final Locale ES_SV = Locale.forLanguageTag("es-SV");
    private static final DateTimeFormatter FORMATO_DIA = DateTimeFormatter.ofPattern("d 'de' MMMM, yyyy", ES_SV);
    private static final DateTimeFormatter FORMATO_MES = DateTimeFormatter.ofPattern("MMMM yyyy", ES_SV);
    /** Años que se ofrecen al elegir (hacia atrás desde el actual). */
    private static final int ANIOS_ATRAS = 5;

    private MisArticulosRepository repository;
    private Periodo periodo = Periodo.DIA;
    private Vista vista = Vista.MAS_VENDIDOS;
    /** Último período cargado (para cambiar de vista en Día sin volver a consultar). */
    private ResumenArticulos.Periodo ultimoPeriodo;
    /** Último corte mostrado: es el que se imprime. */
    private CorteArticulos.Corte ultimoCorte;
    private final ImpresoraHelper impresoraHelper = new ImpresoraHelper();
    private boolean imprimiendo;
    private Button btnImprimirCorte;

    private final ActivityResultLauncher<String> solicitarPermisoBluetooth =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), concedido -> {
                if (concedido) continuarConImpresion();
                else Toast.makeText(getContext(), R.string.permiso_bluetooth_requerido, Toast.LENGTH_SHORT).show();
            });

    private final ActivityResultLauncher<Intent> seleccionarImpresora =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), resultado -> {
                if (resultado.getResultCode() == android.app.Activity.RESULT_OK && resultado.getData() != null) {
                    String mac = resultado.getData().getStringExtra(SeleccionarImpresoraActivity.EXTRA_MAC_SELECCIONADA);
                    if (mac != null) imprimir(mac);
                }
            });
    private LocalDate fecha = LocalDate.now(MisArticulosRepository.ZONA);
    /** Cada carga tiene un número; si llega la respuesta de una carga vieja, se ignora. */
    private int cargaActual;

    private RecyclerView recycler;
    private ArticulosAdapter adapterArticulos;
    private MesesArticulosAdapter adapterMeses;
    private CorteAdapter adapterCorte;
    private View chipsVista;
    private EstadoListaHelper estado;
    private View resumen;
    private TextView txtPeriodo, txtTotalArticulos, txtDetalle, txtAvisoIncompleto, txtTituloLista, txtNotaCorte;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_mis_articulos, container, false);
        repository = new MisArticulosRepository(requireContext());

        recycler = view.findViewById(R.id.recycler_articulos);
        recycler.setLayoutManager(new LinearLayoutManager(getContext()));
        adapterArticulos = new ArticulosAdapter();
        adapterMeses = new MesesArticulosAdapter();
        adapterCorte = new CorteAdapter();
        recycler.setAdapter(adapterArticulos);

        estado = new EstadoListaHelper(view, recycler);
        resumen = view.findViewById(R.id.resumen_articulos);
        txtPeriodo = view.findViewById(R.id.txt_periodo_articulos);
        txtTotalArticulos = view.findViewById(R.id.txt_total_articulos);
        txtDetalle = view.findViewById(R.id.txt_detalle_articulos);
        txtAvisoIncompleto = view.findViewById(R.id.txt_aviso_incompleto);
        txtTituloLista = view.findViewById(R.id.txt_titulo_lista_articulos);
        txtNotaCorte = view.findViewById(R.id.txt_nota_corte);
        btnImprimirCorte = view.findViewById(R.id.btn_imprimir_corte);
        btnImprimirCorte.setOnClickListener(v -> onClickImprimir());

        ChipGroup chipsVistaGrupo = view.findViewById(R.id.chips_vista_articulos);
        chipsVista = chipsVistaGrupo;
        chipsVistaGrupo.setOnCheckedStateChangeListener((group, ids) -> {
            if (ids.isEmpty()) return;
            vista = ids.get(0) == R.id.chip_vista_corte ? Vista.CORTE : Vista.MAS_VENDIDOS;
            // Si la carga del día sigue en curso, ella muestra la vista elegida al terminar
            if (periodo != Periodo.DIA || ultimoPeriodo == null) return;
            if (vista == Vista.CORTE) cargarCorte(++cargaActual);
            else mostrarMasVendidos();
        });

        ChipGroup chips = view.findViewById(R.id.chips_periodo_articulos);
        chips.setOnCheckedStateChangeListener((group, ids) -> {
            if (ids.isEmpty()) return;
            int id = ids.get(0);
            periodo = id == R.id.chip_mes_articulos ? Periodo.MES
                    : id == R.id.chip_anio_articulos ? Periodo.ANIO : Periodo.DIA;
            actualizarEtiqueta();
            cargar();
        });

        view.findViewById(R.id.btn_anterior_articulos).setOnClickListener(v -> mover(-1));
        view.findViewById(R.id.btn_siguiente_articulos).setOnClickListener(v -> mover(1));
        txtPeriodo.setOnClickListener(v -> elegirFecha());

        actualizarEtiqueta();
        cargar();
        return view;
    }

    private void cargar() {
        int carga = ++cargaActual;
        estado.mostrarCargando();
        resumen.setVisibility(View.GONE);
        txtNotaCorte.setVisibility(View.GONE);
        btnImprimirCorte.setVisibility(View.GONE);
        ultimoPeriodo = null;
        ultimoCorte = null;
        // En Día se elige entre más vendidos y corte; en Mes y Año hay un solo título
        chipsVista.setVisibility(periodo == Periodo.DIA ? View.VISIBLE : View.GONE);
        txtTituloLista.setVisibility(periodo == Periodo.DIA ? View.GONE : View.VISIBLE);

        if (periodo == Periodo.ANIO) {
            txtTituloLista.setText(R.string.por_mes);
            recycler.setAdapter(adapterMeses);
            repository.cargarAnio(fecha.getYear(), new MisArticulosRepository.AnioCallback() {
                @Override public void onExito(ResumenAnio.Totales totales) {
                    if (!vigente(carga)) return;
                    mostrarAnio(totales);
                }
                @Override public void onError(Exception e) { mostrarError(carga, e); }
            });
            return;
        }

        txtTituloLista.setText(R.string.mas_vendidos);
        recycler.setAdapter(adapterArticulos);
        LocalDate desde = periodo == Periodo.MES ? fecha.withDayOfMonth(1) : fecha;
        LocalDate hasta = periodo == Periodo.MES ? desde.plusMonths(1) : desde.plusDays(1);
        repository.cargarPeriodo(desde, hasta, new MisArticulosRepository.PeriodoCallback() {
            @Override public void onExito(ResumenArticulos.Periodo p, boolean completo) {
                if (!vigente(carga)) return;
                mostrarPeriodo(p, completo, carga);
            }
            @Override public void onError(Exception e) { mostrarError(carga, e); }
        });
    }

    private boolean vigente(int carga) {
        return isAdded() && carga == cargaActual;
    }

    private void mostrarPeriodo(ResumenArticulos.Periodo p, boolean completo, int carga) {
        ultimoPeriodo = p;
        resumen.setVisibility(View.VISIBLE);
        txtTotalArticulos.setText(String.valueOf(p.getArticulos()));
        txtDetalle.setText(getString(R.string.resumen_articulos_periodo,
                p.getTickets(), p.getProductosDistintos(), p.getTotal(), p.getGanancia()));
        txtAvisoIncompleto.setVisibility(completo ? View.GONE : View.VISIBLE);

        if (periodo == Periodo.DIA && vista == Vista.CORTE) {
            cargarCorte(carga);
        } else {
            mostrarMasVendidos();
        }
    }

    private void mostrarMasVendidos() {
        txtNotaCorte.setVisibility(View.GONE);
        btnImprimirCorte.setVisibility(View.GONE);
        recycler.setAdapter(adapterArticulos);
        adapterArticulos.actualizar(ultimoPeriodo.getProductos());
        if (ultimoPeriodo.getProductos().isEmpty()) {
            estado.mostrarVacio(R.string.sin_articulos_periodo, R.drawable.ic_inventario);
        } else {
            estado.mostrarContenido();
        }
    }

    /** Corte del día del carrito actual; lo vendido de días sin movimientos sale del período ya cargado. */
    private void cargarCorte(int carga) {
        estado.mostrarCargando();
        txtNotaCorte.setVisibility(View.GONE);
        btnImprimirCorte.setVisibility(View.GONE);
        ultimoCorte = null;
        repository.cargarCorte(fecha, ultimoPeriodo.getProductos(), new MisArticulosRepository.CorteCallback() {
            @Override public void onExito(CorteArticulos.Corte corte) {
                if (!vigente(carga)) return;
                mostrarCorte(corte);
            }
            @Override public void onSinCarrito() {
                if (!vigente(carga)) return;
                recycler.setAdapter(adapterCorte);
                estado.mostrarVacio(R.string.corte_sin_carrito, R.drawable.ic_carrito);
            }
            @Override public void onError(Exception e) { mostrarError(carga, e); }
        });
    }

    private void mostrarCorte(CorteArticulos.Corte corte) {
        ultimoCorte = corte;
        btnImprimirCorte.setVisibility(corte.getFilas().isEmpty() ? View.GONE : View.VISIBLE);
        recycler.setAdapter(adapterCorte);
        adapterCorte.actualizar(corte);

        txtNotaCorte.setVisibility(View.VISIBLE);
        int noCuadran = corte.getFilasQueNoCuadran();
        if (corte.isSinMovimientos()) {
            txtNotaCorte.setText(R.string.corte_nota_sin_movimientos);
            txtNotaCorte.setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.gris_texto_secundario));
        } else if (noCuadran > 0) {
            txtNotaCorte.setText(getString(R.string.corte_nota_totales, corte.getVendido(), corte.getQueda())
                    + "\n" + getString(R.string.corte_nota_no_cuadran, noCuadran));
            txtNotaCorte.setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.rojo_texto));
        } else {
            txtNotaCorte.setText(getString(R.string.corte_nota_totales, corte.getVendido(), corte.getQueda()));
            txtNotaCorte.setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.gris_texto_secundario));
        }

        if (corte.getFilas().isEmpty()) {
            txtNotaCorte.setVisibility(View.GONE);
            estado.mostrarVacio(R.string.corte_vacio, R.drawable.ic_inventario);
        } else {
            estado.mostrarContenido();
        }
    }

    private void mostrarAnio(ResumenAnio.Totales t) {
        resumen.setVisibility(View.VISIBLE);
        txtTotalArticulos.setText(String.valueOf(t.getArticulos()));
        txtDetalle.setText(getString(R.string.resumen_articulos_anio, t.getTickets(), t.getTotal(), t.getGanancia()));
        txtAvisoIncompleto.setVisibility(View.GONE);

        adapterMeses.actualizar(t.getMeses());
        if (t.getTickets() == 0) {
            estado.mostrarVacio(R.string.sin_articulos_anio, R.drawable.ic_inventario);
        } else {
            estado.mostrarContenido();
        }
    }

    private void mostrarError(int carga, Exception e) {
        if (!vigente(carga)) return;
        resumen.setVisibility(View.GONE);
        estado.mostrarError(ErroresFirestore.traducir(requireContext(), e), this::cargar);
    }

    // ------------------------------------------------------------------ imprimir

    private void onClickImprimir() {
        if (ultimoCorte == null || imprimiendo) return;
        if (!PermisosBluetooth.tienePermisoConectar(requireContext())) {
            solicitarPermisoBluetooth.launch(PermisosBluetooth.permisoRequerido());
            return;
        }
        continuarConImpresion();
    }

    /** Como en la factura: impresora guardada, o elegir una. */
    private void continuarConImpresion() {
        if (!isAdded()) return;
        String mac = PreferenciasImpresora.obtenerMac(requireContext());
        if (mac != null) {
            imprimir(mac);
        } else {
            seleccionarImpresora.launch(new Intent(getContext(), SeleccionarImpresoraActivity.class));
        }
    }

    private void imprimir(String mac) {
        if (!isAdded() || ultimoCorte == null || imprimiendo) return;
        imprimiendo = true;
        btnImprimirCorte.setEnabled(false);
        btnImprimirCorte.setText(R.string.imprimiendo);

        // El nombre del carrito se lee una vez por sesión; si falla, se imprime el código
        repository.nombreCarritoActivo(nombreCarrito -> enviarAImpresora(mac, nombreCarrito));
    }

    private void enviarAImpresora(String mac, String nombreCarrito) {
        Context appContext = getContext() != null ? getContext().getApplicationContext() : null;
        if (!isAdded() || ultimoCorte == null || appContext == null) {
            imprimiendo = false;
            return;
        }
        SessionManager sesion = SessionManager.getInstance();
        TextoCorteImpreso.Documento documento = TextoCorteImpreso.armar(ultimoCorte,
                fecha.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")), sesion.getNombre(),
                nombreCarrito, textosImpresos());

        impresoraHelper.imprimirTexto(appContext, mac, documento.getTitulo(), documento.getLineas(),
                new ImpresoraHelper.ImpresionCallback() {
                    @Override public void onExito() {
                        imprimiendo = false;
                        Toast.makeText(appContext, R.string.corte_impreso, Toast.LENGTH_SHORT).show();
                        if (!isAdded()) return;
                        btnImprimirCorte.setEnabled(true);
                        btnImprimirCorte.setText(R.string.imprimir_corte);
                    }

                    @Override public void onError(String mensaje) {
                        imprimiendo = false;
                        if (!isAdded()) {
                            Toast.makeText(appContext, mensaje, Toast.LENGTH_LONG).show();
                            return;
                        }
                        btnImprimirCorte.setEnabled(true);
                        btnImprimirCorte.setText(R.string.imprimir_corte);
                        // Mismos mensajes que la factura: impresora no encontrada o impresión interrumpida
                        new AlertDialog.Builder(requireContext())
                                .setTitle(R.string.no_se_pudo_imprimir)
                                .setMessage(getString(R.string.corte_impresion_fallo, mensaje))
                                .setPositiveButton(R.string.reintentar, (d, w) -> imprimir(mac))
                                .setNegativeButton(R.string.cerrar, null)
                                .show();
                    }
                });
    }

    private TextoCorteImpreso.Textos textosImpresos() {
        return new TextoCorteImpreso.Textos(
                getString(R.string.corte_impreso_titulo), getString(R.string.corte_impreso_vendedor),
                getString(R.string.corte_impreso_carrito), getString(R.string.corte_impreso_producto),
                getString(R.string.corte_impreso_rec), getString(R.string.corte_impreso_dev),
                getString(R.string.corte_impreso_ven), getString(R.string.corte_impreso_qda),
                getString(R.string.corte_impreso_total_vendido), getString(R.string.corte_impreso_total_queda),
                getString(R.string.corte_impreso_por_ti), getString(R.string.corte_impreso_por_otros),
                getString(R.string.corte_impreso_sin_movimientos), getString(R.string.corte_impreso_no_cuadran),
                getString(R.string.corte_impreso_leyenda));
    }

    // ------------------------------------------------------------------ navegación

    private void mover(int delta) {
        LocalDate nueva = periodo == Periodo.DIA ? fecha.plusDays(delta)
                : periodo == Periodo.MES ? fecha.plusMonths(delta) : fecha.plusYears(delta);
        LocalDate hoy = LocalDate.now(MisArticulosRepository.ZONA);
        if (nueva.isAfter(hoy)) {
            // Al avanzar de mes o año se puede caer en un día futuro del período actual
            if (periodo != Periodo.DIA && !inicioDelPeriodo(nueva).isAfter(hoy)) {
                nueva = hoy;
            } else {
                Toast.makeText(getContext(), R.string.sin_periodos_futuros, Toast.LENGTH_SHORT).show();
                return;
            }
        }
        fecha = nueva;
        actualizarEtiqueta();
        cargar();
    }

    private LocalDate inicioDelPeriodo(LocalDate d) {
        return periodo == Periodo.MES ? d.withDayOfMonth(1)
                : periodo == Periodo.ANIO ? d.withDayOfYear(1) : d;
    }

    private void actualizarEtiqueta() {
        LocalDate hoy = LocalDate.now(MisArticulosRepository.ZONA);
        String texto;
        if (periodo == Periodo.ANIO) {
            texto = String.valueOf(fecha.getYear());
        } else if (periodo == Periodo.MES) {
            texto = capitalizar(fecha.format(FORMATO_MES));
        } else {
            texto = fecha.equals(hoy)
                    ? getString(R.string.periodo_hoy_fecha, fecha.format(FORMATO_DIA))
                    : fecha.format(FORMATO_DIA);
        }
        txtPeriodo.setText(texto);
    }

    private void elegirFecha() {
        LocalDate hoy = LocalDate.now(MisArticulosRepository.ZONA);
        if (periodo == Periodo.ANIO) {
            String[] anios = new String[ANIOS_ATRAS + 1];
            for (int i = 0; i <= ANIOS_ATRAS; i++) anios[i] = String.valueOf(hoy.getYear() - i);
            new AlertDialog.Builder(requireContext())
                    .setTitle(R.string.elegir_anio)
                    .setItems(anios, (d, i) -> {
                        int anio = hoy.getYear() - i;
                        fecha = anio == hoy.getYear() ? hoy : LocalDate.of(anio, 12, 31);
                        actualizarEtiqueta();
                        cargar();
                    })
                    .show();
            return;
        }
        // Día y Mes: se elige un día (en Mes cuenta su mes), como en Mis ventas
        DatePickerDialog dialog = new DatePickerDialog(requireContext(),
                (v, year, month, day) -> {
                    fecha = LocalDate.of(year, month + 1, day);
                    actualizarEtiqueta();
                    cargar();
                },
                fecha.getYear(), fecha.getMonthValue() - 1, fecha.getDayOfMonth());
        dialog.getDatePicker().setMaxDate(System.currentTimeMillis());
        dialog.show();
    }

    private static String capitalizar(String texto) {
        return texto.isEmpty() ? texto : texto.substring(0, 1).toUpperCase(ES_SV) + texto.substring(1);
    }
}
