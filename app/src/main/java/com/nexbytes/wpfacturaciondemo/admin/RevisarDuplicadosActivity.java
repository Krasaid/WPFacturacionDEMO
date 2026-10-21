package com.nexbytes.wpfacturaciondemo.admin;

import android.os.Bundle;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.firebase.firestore.FirebaseFirestore;
import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoPublicador;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoTrabajoLocal;
import com.nexbytes.wpfacturaciondemo.inventario.DuplicadosRepository;
import com.nexbytes.wpfacturaciondemo.inventario.FichaDuplicado;
import com.nexbytes.wpfacturaciondemo.inventario.FusionRepository;
import com.nexbytes.wpfacturaciondemo.inventario.GrupoDuplicados;
import com.nexbytes.wpfacturaciondemo.inventario.PlanFusion;
import com.nexbytes.wpfacturaciondemo.inventario.ProductoInventario;
import com.nexbytes.wpfacturaciondemo.inventario.ReglasFusion;
import com.nexbytes.wpfacturaciondemo.util.ErroresFirestore;
import com.nexbytes.wpfacturaciondemo.util.EstadoListaHelper;
import com.nexbytes.wpfacturaciondemo.util.InsetsUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Admin: productos de inventario_maestro que parecen creados dos veces con distinto código. */
public class RevisarDuplicadosActivity extends AppCompatActivity implements GruposDuplicadosAdapter.AccionesListener {

    private final DuplicadosRepository repository = new DuplicadosRepository();
    private final FusionRepository fusionRepository = new FusionRepository();
    private AlertDialog dialogoProgreso;
    private boolean modoDescartados;
    private GruposDuplicadosAdapter adapter;
    private EstadoListaHelper estado;
    private TextView txtResumen;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_revisar_duplicados);

        MaterialToolbar toolbar = findViewById(R.id.toolbar_duplicados);
        InsetsUtils.aplicarInsetsConToolbar(findViewById(R.id.revisar_duplicados_raiz), toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        RecyclerView recycler = findViewById(R.id.recycler_duplicados);
        recycler.setLayoutManager(new LinearLayoutManager(this));
        adapter = new GruposDuplicadosAdapter(this);
        recycler.setAdapter(adapter);

        estado = new EstadoListaHelper(findViewById(R.id.revisar_duplicados_raiz), recycler);
        txtResumen = findViewById(R.id.txt_resumen_duplicados);

        com.google.android.material.chip.ChipGroup modos = findViewById(R.id.chips_modo_duplicados);
        modos.setOnCheckedStateChangeListener((group, ids) -> {
            if (ids.isEmpty()) return;
            modoDescartados = ids.get(0) == R.id.modo_descartados;
            adapter.setModoDescartados(modoDescartados);
            cargar();
        });

        cargar();
    }

    // --- Eliminar y "no son el mismo" ---

    @Override
    public void onEliminar(FichaDuplicado duplicado) {
        ProductoInventario p = duplicado.getProducto();
        if (duplicado.getStockTotal() > 0) {
            new AlertDialog.Builder(this)
                    .setTitle(R.string.duplicado_eliminar)
                    .setMessage(getString(R.string.duplicado_eliminar_con_unidades, nombre(p), duplicado.getStockTotal()))
                    .setPositiveButton(R.string.entendido, null)
                    .show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.duplicado_eliminar)
                .setMessage(getString(R.string.duplicado_eliminar_confirmar, nombre(p), p.getSku()))
                .setPositiveButton(R.string.eliminar, (d, w) -> {
                    mostrarProgreso(R.string.duplicado_eliminando);
                    repository.eliminarDuplicado(p.getSku(), new DuplicadosRepository.SimpleCallback() {
                        @Override public void onExito() {
                            if (isFinishing() || isDestroyed()) return;
                            ocultarProgreso();
                            Toast.makeText(RevisarDuplicadosActivity.this,
                                    getString(R.string.duplicado_eliminado, nombre(p)), Toast.LENGTH_LONG).show();
                            cargar();
                        }
                        @Override public void onError(String mensaje) {
                            if (isFinishing() || isDestroyed()) return;
                            ocultarProgreso();
                            new AlertDialog.Builder(RevisarDuplicadosActivity.this)
                                    .setTitle(R.string.baja_no_se_pudo)
                                    .setMessage(mensaje)
                                    .setPositiveButton(R.string.entendido, null)
                                    .show();
                        }
                    });
                })
                .setNegativeButton(R.string.cancelar, null)
                .show();
    }

    @Override
    public void onNoSonElMismo(GrupoDuplicados grupo) {
        List<String> ids = new ArrayList<>();
        StringBuilder nombres = new StringBuilder();
        for (FichaDuplicado f : grupo.getFichas()) {
            ids.add(f.getProducto().getSku());
            nombres.append("\n• ").append(nombre(f.getProducto())).append(" (").append(f.getProducto().getSku()).append(")");
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.duplicado_no_son_titulo)
                .setMessage(getString(R.string.duplicado_no_son_confirmar, nombres.toString()))
                .setPositiveButton(R.string.duplicado_no_son_el_mismo, (d, w) ->
                        repository.marcarNoSonElMismo(ids, new DuplicadosRepository.SimpleCallback() {
                            @Override public void onExito() {
                                if (isFinishing() || isDestroyed()) return;
                                Toast.makeText(RevisarDuplicadosActivity.this, R.string.duplicado_no_son_ok, Toast.LENGTH_SHORT).show();
                                cargar();
                            }
                            @Override public void onError(String mensaje) {
                                if (isFinishing() || isDestroyed()) return;
                                Toast.makeText(RevisarDuplicadosActivity.this, mensaje, Toast.LENGTH_LONG).show();
                            }
                        }))
                .setNegativeButton(R.string.cancelar, null)
                .show();
    }

    @Override
    public void onVolverARevisar(GrupoDuplicados grupo) {
        List<String> ids = new ArrayList<>();
        for (FichaDuplicado f : grupo.getFichas()) ids.add(f.getProducto().getSku());
        repository.volverARevisar(ids, new DuplicadosRepository.SimpleCallback() {
            @Override public void onExito() {
                if (isFinishing() || isDestroyed()) return;
                Toast.makeText(RevisarDuplicadosActivity.this, R.string.duplicado_volver_ok, Toast.LENGTH_SHORT).show();
                cargar();
            }
            @Override public void onError(String mensaje) {
                if (isFinishing() || isDestroyed()) return;
                Toast.makeText(RevisarDuplicadosActivity.this, mensaje, Toast.LENGTH_LONG).show();
            }
        });
    }

    // --- Fusionar ---

    @Override
    public void onFusionar(FichaDuplicado seQueda, FichaDuplicado duplicado) {
        prepararFusion(seQueda.getProducto().getSku(), duplicado.getProducto().getSku());
    }

    /** Lee el estado actual del servidor; luego pregunta precios (si hace falta) y confirma. */
    private void prepararFusion(String seQuedaId, String duplicadoId) {
        mostrarProgreso(R.string.fusion_preparando);
        fusionRepository.prepararPlan(seQuedaId, duplicadoId, new FusionRepository.PlanCallback() {
            @Override
            public void onExito(PlanFusion plan) {
                if (isFinishing() || isDestroyed()) return;
                ocultarProgreso();
                preguntarPrecios(plan, new HashMap<>());
            }

            @Override
            public void onError(String mensaje) {
                if (isFinishing() || isDestroyed()) return;
                ocultarProgreso();
                Toast.makeText(RevisarDuplicadosActivity.this, mensaje, Toast.LENGTH_LONG).show();
            }
        });
    }

    /** Un carrito a la vez: en los que los dos tienen unidades a distinto precio, el admin elige. */
    private void preguntarPrecios(PlanFusion plan, Map<String, ReglasFusion.Eleccion> elecciones) {
        List<PlanFusion.Carrito> pendientes = plan.getConflictosDePrecio(elecciones);
        if (pendientes.isEmpty()) {
            confirmar(plan, elecciones);
            return;
        }
        PlanFusion.Carrito c = pendientes.get(0);
        ProductoInventario seQueda = plan.getSeQueda();
        ProductoInventario duplicado = plan.getDuplicado();

        if (!c.isExisteSeQueda()) {
            // El que se queda no está en este carrito: precio actual del carrito o el de su inventario
            new AlertDialog.Builder(this)
                    .setTitle(getString(R.string.fusion_precio_titulo, c.getNombre()))
                    .setMessage(getString(R.string.fusion_precio_mensaje_nuevo,
                            nombre(duplicado), c.getBaseDuplicado(), nombre(seQueda), seQueda.getPrecioBase()))
                    .setPositiveButton(getString(R.string.fusion_precio_actual_carrito, c.getBaseDuplicado()), (d, w) -> {
                        elecciones.put(c.getCarritoId(), ReglasFusion.Eleccion.duplicado(c.getBaseDuplicado()));
                        preguntarPrecios(plan, elecciones);
                    })
                    .setNegativeButton(getString(R.string.fusion_precio_inventario, seQueda.getPrecioBase()), (d, w) -> {
                        elecciones.put(c.getCarritoId(), ReglasFusion.Eleccion.seQueda(seQueda.getPrecioBase()));
                        preguntarPrecios(plan, elecciones);
                    })
                    .setNeutralButton(R.string.cancelar, null)
                    .show();
            return;
        }

        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.fusion_precio_titulo, c.getNombre()))
                .setMessage(getString(R.string.fusion_precio_mensaje,
                        nombre(seQueda), c.getBaseSeQueda(), nombre(duplicado), c.getBaseDuplicado()))
                .setPositiveButton(getString(R.string.fusion_precio_se_queda, c.getBaseSeQueda()), (d, w) -> {
                    elecciones.put(c.getCarritoId(), ReglasFusion.Eleccion.seQueda(c.getBaseSeQueda()));
                    preguntarPrecios(plan, elecciones);
                })
                .setNegativeButton(getString(R.string.fusion_precio_duplicado, c.getBaseDuplicado()), (d, w) -> {
                    elecciones.put(c.getCarritoId(), ReglasFusion.Eleccion.duplicado(c.getBaseDuplicado()));
                    preguntarPrecios(plan, elecciones);
                })
                .setNeutralButton(R.string.cancelar, null)
                .show();
    }

    private void confirmar(PlanFusion plan, Map<String, ReglasFusion.Eleccion> elecciones) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.fusion_confirmar_titulo)
                .setMessage(resumen(plan, elecciones))
                .setPositiveButton(R.string.fusion_confirmar, (d, w) -> ejecutar(plan, elecciones))
                .setNegativeButton(R.string.cancelar, null)
                .show();
    }

    private String resumen(PlanFusion plan, Map<String, ReglasFusion.Eleccion> elecciones) {
        ProductoInventario seQueda = plan.getSeQueda();
        ProductoInventario duplicado = plan.getDuplicado();
        StringBuilder sb = new StringBuilder(getString(R.string.fusion_resumen_intro,
                nombre(duplicado), duplicado.getSku(), nombre(seQueda), seQueda.getSku()));

        sb.append("\n\n");
        if (duplicado.getStockAlmacen() > 0) {
            sb.append(getString(R.string.fusion_resumen_bodega, duplicado.getStockAlmacen(),
                    seQueda.getStockAlmacen(), seQueda.getStockAlmacen() + duplicado.getStockAlmacen()));
        } else {
            sb.append(getString(R.string.fusion_resumen_bodega_vacia));
        }

        for (PlanFusion.Carrito c : plan.getCarritosConDuplicado()) {
            ReglasFusion.ResultadoCarrito r = plan.resolver(c, elecciones.get(c.getCarritoId()));
            sb.append("\n");
            if (r.isCreaDocumento()) {
                sb.append(getString(R.string.fusion_resumen_carrito_nuevo, c.getNombre(),
                        c.getCantDuplicado(), r.getPrecioBase()));
            } else {
                sb.append(getString(R.string.fusion_resumen_carrito, c.getNombre(), c.getCantDuplicado(),
                        r.getAntes(), r.getDespues(), r.getPrecioBase()));
            }
        }

        sb.append("\n").append(getString(R.string.fusion_resumen_inactivo, nombre(duplicado), duplicado.getSku()));
        if (plan.isDuplicadoEnCatalogo()) {
            sb.append("\n").append(getString(R.string.fusion_resumen_catalogo));
        }
        sb.append("\n").append(getString(R.string.fusion_resumen_ventas));
        return sb.toString();
    }

    private void ejecutar(PlanFusion plan, Map<String, ReglasFusion.Eleccion> elecciones) {
        mostrarProgreso(R.string.fusion_fusionando);
        fusionRepository.fusionar(plan, elecciones, new FusionRepository.FusionCallback() {
            @Override
            public void onExito(boolean despublicar) {
                if (isFinishing() || isDestroyed()) return;
                ocultarProgreso();
                Toast.makeText(RevisarDuplicadosActivity.this, getString(R.string.fusion_ok,
                        nombre(plan.getDuplicado()), nombre(plan.getSeQueda())), Toast.LENGTH_LONG).show();
                if (despublicar) despublicar(plan.getDuplicado());
                cargar();
            }

            @Override
            public void onPlanCambio() {
                if (isFinishing() || isDestroyed()) return;
                ocultarProgreso();
                Toast.makeText(RevisarDuplicadosActivity.this, R.string.fusion_datos_cambiaron, Toast.LENGTH_LONG).show();
                prepararFusion(plan.getSeQueda().getSku(), plan.getDuplicado().getSku());
            }

            @Override
            public void onError(String mensaje) {
                if (isFinishing() || isDestroyed()) return;
                ocultarProgreso();
                Toast.makeText(RevisarDuplicadosActivity.this, mensaje, Toast.LENGTH_LONG).show();
            }
        });
    }

    /** Después de la fusión: el duplicado deja de verse en la web (no se borran sus fotos). */
    private void despublicar(ProductoInventario duplicado) {
        FirebaseFirestore cliente = FirebaseFirestore.getInstance();
        CatalogoTrabajoLocal.IO.execute(() -> {
            Exception error = null;
            try { new CatalogoPublicador(cliente).despublicar(duplicado.getSku()); } catch (Exception e) { error = e; }
            Exception fallo = error;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                Toast.makeText(this, fallo == null
                        ? getString(R.string.fusion_despublicado, nombre(duplicado))
                        : getString(R.string.fusion_despublicar_error, nombre(duplicado)), Toast.LENGTH_LONG).show();
            });
        });
    }

    private void mostrarProgreso(int mensaje) {
        ocultarProgreso();
        ProgressBar barra = new ProgressBar(this);
        int margen = (int) (24 * getResources().getDisplayMetrics().density);
        barra.setPadding(margen, margen, margen, margen);
        dialogoProgreso = new AlertDialog.Builder(this)
                .setTitle(mensaje)
                .setView(barra)
                .setCancelable(false)
                .show();
    }

    private void ocultarProgreso() {
        if (dialogoProgreso != null) {
            dialogoProgreso.dismiss();
            dialogoProgreso = null;
        }
    }

    private String nombre(ProductoInventario p) {
        return p.getNombre() != null ? p.getNombre() : p.getSku();
    }

    private void cargar() {
        estado.mostrarCargando();
        txtResumen.setVisibility(View.GONE);

        boolean descartados = modoDescartados;
        repository.cargarRevision(descartados, new DuplicadosRepository.RevisionCallback() {
            @Override
            public void onExito(List<GrupoDuplicados> grupos) {
                if (isFinishing() || isDestroyed() || descartados != modoDescartados) return;
                adapter.actualizar(grupos);
                if (grupos.isEmpty()) {
                    estado.mostrarVacio(descartados ? R.string.sin_descartados : R.string.sin_duplicados,
                            R.drawable.ic_inventario);
                    return;
                }
                txtResumen.setText(getString(descartados ? R.string.duplicados_resumen_descartados
                        : R.string.duplicados_resumen, grupos.size()));
                txtResumen.setVisibility(View.VISIBLE);
                estado.mostrarContenido();
            }

            @Override
            public void onError(Exception e) {
                if (isFinishing() || isDestroyed()) return;
                estado.mostrarError(ErroresFirestore.traducir(RevisarDuplicadosActivity.this, e),
                        RevisarDuplicadosActivity.this::cargar);
            }
        });
    }
}
