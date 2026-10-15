package com.nexbytes.wpfacturaciondemo.vendedor;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.SessionManager;
import com.nexbytes.wpfacturaciondemo.impresion.ImpresoraHelper;
import com.nexbytes.wpfacturaciondemo.impresion.PermisosBluetooth;
import com.nexbytes.wpfacturaciondemo.impresion.PreferenciasImpresora;
import com.nexbytes.wpfacturaciondemo.impresion.SeleccionarImpresoraActivity;
import com.nexbytes.wpfacturaciondemo.util.Config;
import com.nexbytes.wpfacturaciondemo.util.FechaUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class DetalleFacturaDialogFragment extends BottomSheetDialogFragment {

    private static final String ARG_VENTA_ID = "venta_id";
    private static final String ARG_MODO_CONFIRMACION = "modo_confirmacion";

    private final ImpresoraHelper impresoraHelper = new ImpresoraHelper();
    private Venta ventaActual;
    private View rootView;
    private boolean imprimiendo = false;

    private final ActivityResultLauncher<String> solicitarPermisoBluetooth =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), concedido -> {
                if (Config.DEBUG) Log.d("WP_BT", "Resultado del permiso: " + concedido);
                if (concedido) {
                    continuarConImpresion();
                } else {
                    Toast.makeText(getContext(), R.string.permiso_bluetooth_requerido, Toast.LENGTH_SHORT).show();
                }
            });

    private final ActivityResultLauncher<Intent> seleccionarImpresoraLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), resultado -> {
                if (resultado.getResultCode() == Activity.RESULT_OK && resultado.getData() != null) {
                    String mac = resultado.getData().getStringExtra(SeleccionarImpresoraActivity.EXTRA_MAC_SELECCIONADA);
                    if (mac != null) {
                        imprimir(mac);
                    }
                }
            });

    public static DetalleFacturaDialogFragment newInstance(String ventaId, boolean modoConfirmacion) {
        DetalleFacturaDialogFragment f = new DetalleFacturaDialogFragment();
        Bundle args = new Bundle();
        args.putString(ARG_VENTA_ID, ventaId);
        args.putBoolean(ARG_MODO_CONFIRMACION, modoConfirmacion);
        f.setArguments(args);
        return f;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        rootView = inflater.inflate(R.layout.fragment_detalle_factura, container, false);
        
        String ventaId = getArguments() != null ? getArguments().getString(ARG_VENTA_ID) : null;
        boolean modoConfirmacion = getArguments() != null && getArguments().getBoolean(ARG_MODO_CONFIRMACION, false);

        if (modoConfirmacion) {
            setCancelable(false);

            TextView txtTitulo = rootView.findViewById(R.id.txt_titulo_factura);
            txtTitulo.setText(R.string.venta_registrada_titulo);

            Button btnCerrar = rootView.findViewById(R.id.btn_cerrar_factura);
            btnCerrar.setVisibility(View.VISIBLE);
            btnCerrar.setText(R.string.no_imprimir);
            btnCerrar.setOnClickListener(v -> dismiss());
        }

        Button btnImprimir = rootView.findViewById(R.id.btn_imprimir_factura);
        btnImprimir.setEnabled(false);
        btnImprimir.setOnClickListener(v -> onClickImprimir());

        if (ventaId != null) {
            cargarVenta(ventaId, btnImprimir, modoConfirmacion);
        }
        return rootView;
    }

    @Override
    public void onStart() {
        super.onStart();
        if (getDialog() == null) return;
        View bottomSheet = getDialog().findViewById(
                com.google.android.material.R.id.design_bottom_sheet);
        if (bottomSheet == null) return;
        BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(bottomSheet);
        behavior.setSkipCollapsed(true);
        behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
        if (getArguments() != null && getArguments().getBoolean(ARG_MODO_CONFIRMACION, false)) {
            behavior.setDraggable(false);
        }
    }

    private void cargarVenta(String ventaId, Button btnImprimir, boolean modoConfirmacion) {
        FirebaseFirestore db = FirebaseFirestore.getInstance();

        db.collection("ventas").document(ventaId).get()
            .addOnSuccessListener(doc -> {
                if (!isAdded()) return;

                if (!doc.exists()) {
                    if (Config.DEBUG) Log.e("WP_FACTURA", "El ticket no existe: " + ventaId);
                    mostrarError("No se encontró la factura");
                    return;
                }

                ventaActual = Venta.desde(doc);
                poblarCabecera(ventaActual);
                
                if (!modoConfirmacion && !ventaActual.isImpreso() && !ventaActual.isAnulada()) {
                    btnImprimir.setText(R.string.imprimir_ahora);
                    rootView.findViewById(R.id.txt_aviso_sin_imprimir).setVisibility(View.VISIBLE);
                }

                String uidActual = SessionManager.getInstance().getUid();
                boolean esAdmin = "ADMIN".equals(SessionManager.getInstance().getRol());
                boolean esMiVenta = uidActual != null && uidActual.equals(ventaActual.getVendedorId());
                boolean esDeHoy = ventaActual.getFecha() != null
                        && ventaActual.getFecha().equals(FechaUtils.fechaHoyISO());

                Button btnAnular = rootView.findViewById(R.id.btn_anular_venta);
                boolean puedeAnular = !modoConfirmacion
                        && esDeHoy
                        && !ventaActual.isAnulada()
                        && (esAdmin || esMiVenta);

                btnAnular.setVisibility(puedeAnular ? View.VISIBLE : View.GONE);
                btnAnular.setOnClickListener(v -> confirmarAnulacion());

                if (ventaActual.isAnulada()) {
                    rootView.findViewById(R.id.btn_imprimir_factura).setVisibility(View.GONE);
                    TextView aviso = rootView.findViewById(R.id.txt_aviso_anulada);
                    aviso.setVisibility(View.VISIBLE);
                    aviso.setText(getString(R.string.aviso_venta_anulada,
                            FechaUtils.formatearHora(ventaActual.getAnuladaEn())));
                }

                db.collection("ventas").document(ventaId).collection("items").get()
                    .addOnSuccessListener(snap -> {
                        if (!isAdded()) return;
                        if (Config.DEBUG) Log.d("WP_FACTURA", "Items encontrados: " + snap.size());

                        List<Venta.ItemVenta> items = new ArrayList<>();
                        for (DocumentSnapshot d : snap.getDocuments()) {
                            Venta.ItemVenta i = new Venta.ItemVenta();
                            i.nombreProducto = d.getString("nombre_producto");
                            Long cant = d.getLong("cantidad");
                            i.cantidad = cant != null ? cant.intValue() : 0;
                            i.precioVentaUnitario = num(d.get("precio_venta_unitario"));
                            i.precioListaUnitario = num(d.get("precio_lista_unitario"));
                            Long descPct = d.getLong("descuento_porcentaje");
                            i.descuentoPorcentaje = descPct != null ? descPct.intValue() : 0;
                            i.descuentoMonto = num(d.get("descuento_monto"));
                            i.subtotal = num(d.get("subtotal"));
                            items.add(i);
                        }
                        ventaActual.setItems(items);
                        poblarItems(items);
                        btnImprimir.setEnabled(true);
                    })
                    .addOnFailureListener(e -> {
                        if (Config.DEBUG) Log.e("WP_FACTURA", "Error leyendo items", e);
                        if (isAdded()) mostrarError("No se pudieron cargar los productos");
                    });
            })
            .addOnFailureListener(e -> {
                if (Config.DEBUG) Log.e("WP_FACTURA", "Error leyendo la venta", e);
                if (isAdded()) mostrarError("No se pudo cargar la factura");
            });
    }

    private void poblarCabecera(Venta venta) {
        ((TextView) rootView.findViewById(R.id.txt_detalle_total))
                .setText(getString(R.string.formato_total, venta.getTotalTicket()));
        ((TextView) rootView.findViewById(R.id.txt_detalle_hora))
                .setText(venta.getTimestamp() != null
                        ? FechaUtils.formatearHora(venta.getTimestamp())
                        : "—");
    }

    private void poblarItems(List<Venta.ItemVenta> items) {
        LinearLayout contenedor = rootView.findViewById(R.id.contenedor_items_factura);
        contenedor.removeAllViews();

        for (Venta.ItemVenta item : items) {
            View fila = LayoutInflater.from(getContext())
                    .inflate(R.layout.item_linea_factura, contenedor, false);
            ((TextView) fila.findViewById(R.id.txt_linea_producto))
                    .setText(getString(R.string.formato_producto_cantidad, item.nombreProducto, item.cantidad));
            ((TextView) fila.findViewById(R.id.txt_linea_subtotal))
                    .setText(getString(R.string.formato_total, item.subtotal));
            contenedor.addView(fila);
        }
    }

    private void mostrarError(String mensaje) {
        Toast.makeText(getContext(), mensaje, Toast.LENGTH_LONG).show();
        dismiss();
    }

    private static double num(Object o) { return o != null ? ((Number) o).doubleValue() : 0; }

    private void confirmarAnulacion() {
        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.anular_venta_titulo)
                .setMessage(getString(R.string.anular_venta_mensaje, ventaActual.getTotalTicket()))
                .setPositiveButton(R.string.anular, (d, w) -> anular())
                .setNegativeButton(R.string.cancelar, null)
                .show();
    }

    private void anular() {
        new VentasRepository().anularVenta(ventaActual.getId(), new VentasRepository.SimpleCallback() {
            @Override
            public void onExito() {
                if (!isAdded()) return;
                Toast.makeText(getContext(), R.string.venta_anulada, Toast.LENGTH_LONG).show();
                getParentFragmentManager().setFragmentResult("venta_anulada", new Bundle());
                dismiss();
            }

            @Override
            public void onError(String mensaje) {
                if (!isAdded()) return;
                Toast.makeText(getContext(), mensaje, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void onClickImprimir() {
        if (ventaActual == null || ventaActual.getItems() == null) return; 

        boolean tiene = PermisosBluetooth.tienePermisoConectar(requireContext());
        if (Config.DEBUG) Log.d("WP_BT", "SDK=" + android.os.Build.VERSION.SDK_INT + " permiso=" + tiene
                + " solicitando=" + PermisosBluetooth.permisoRequerido());

        if (!tiene) {
            solicitarPermisoBluetooth.launch(PermisosBluetooth.permisoRequerido());
            return;
        }

        continuarConImpresion();
    }

    private void continuarConImpresion() {
        String macGuardada = PreferenciasImpresora.obtenerMac(requireContext());
        if (Config.DEBUG) Log.d("WP_BT", "MAC guardada: [" + macGuardada + "]");

        if (macGuardada != null) {
            imprimir(macGuardada);
        } else {
            if (Config.DEBUG) Log.d("WP_BT", "Sin MAC, abriendo selector de impresora");
            seleccionarImpresoraLauncher.launch(new Intent(getContext(), SeleccionarImpresoraActivity.class));
        }
    }

    private void imprimir(String mac) {
        if (!isAdded() || getContext() == null || imprimiendo) return;
        imprimiendo = true;

        Button btn = rootView.findViewById(R.id.btn_imprimir_factura);
        CharSequence textoOriginal = btn.getText();
        boolean cancelableAntes = isCancelable();
        btn.setEnabled(false);
        btn.setText(R.string.imprimiendo);
        setCancelable(false);

        Context appContext = requireContext().getApplicationContext();

        impresoraHelper.imprimirTicket(appContext, mac, ventaActual, SessionManager.getInstance().getConfiguracionRecibo(), new ImpresoraHelper.ImpresionCallback() {
            @Override
            public void onExito() {
                imprimiendo = false;
                marcarComoImpreso(ventaActual.getId());
                Toast.makeText(appContext, R.string.impresion_exitosa, Toast.LENGTH_SHORT).show();
                if (isAdded()) dismiss();
            }

            @Override
            public void onError(String mensaje) {
                imprimiendo = false;
                if (!isAdded() || getContext() == null) {
                    Toast.makeText(appContext, mensaje, Toast.LENGTH_LONG).show();
                    return;
                }
                btn.setEnabled(true);
                btn.setText(textoOriginal);
                setCancelable(cancelableAntes);
                mostrarOpcionesFalloImpresion(mensaje, mac);
            }
        });
    }

    private void marcarComoImpreso(String ventaId) {
        Map<String, Object> cambios = new HashMap<>();
        cambios.put("impreso", true);
        cambios.put("impreso_en", FieldValue.serverTimestamp());

        FirebaseFirestore.getInstance().collection("ventas").document(ventaId)
                .update(cambios)
                .addOnFailureListener(e -> {
                    if (Config.DEBUG) Log.e("WP_FACTURA", "No se pudo marcar como impreso", e);
                });
    }
    
    private void mostrarOpcionesFalloImpresion(String mensaje, String mac) {
        if (!isAdded() || getContext() == null) return;

        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.no_se_pudo_imprimir)
                .setMessage(getString(R.string.fallo_impresion_detalle, mensaje))
                .setPositiveButton(R.string.reintentar, (d, w) -> {
                    d.dismiss();
                    new Handler(Looper.getMainLooper()).postDelayed(() -> imprimir(mac), 200);
                })
                .setNegativeButton(R.string.guardar_sin_imprimir, (d, w) -> {
                    Toast.makeText(requireContext().getApplicationContext(),
                            R.string.guardada_sin_imprimir, Toast.LENGTH_LONG).show();
                    dismiss();
                })
                .setCancelable(false)
                .show();
    }
}
