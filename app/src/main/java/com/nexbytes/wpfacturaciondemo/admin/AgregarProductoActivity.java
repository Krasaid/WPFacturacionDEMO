package com.nexbytes.wpfacturaciondemo.admin;

import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AlertDialog;

import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.inventario.DetectorDuplicados;
import com.nexbytes.wpfacturaciondemo.inventario.DuplicadosRepository;
import com.nexbytes.wpfacturaciondemo.inventario.InventarioRepository;
import com.nexbytes.wpfacturaciondemo.inventario.ProductoInventario;
import com.nexbytes.wpfacturaciondemo.util.Config;

import java.util.ArrayList;
import java.util.List;

public class AgregarProductoActivity extends AppCompatActivity {

    public static final String EXTRA_SKU_EDITAR = "sku_editar";
    public static final String EXTRA_NOMBRE_ACTUAL = "nombre_actual";
    public static final String EXTRA_PRECIO_ACTUAL = "precio_actual";
    public static final String EXTRA_DESCUENTO_MAX_ACTUAL = "descuento_max_actual";

    private final InventarioRepository repository = new InventarioRepository();
    private String skuEditar; // null = modo crear
    /** Ids de los parecidos cuando el admin confirmó "Es un producto distinto". */
    private List<String> idsParecidosConfirmados;
    private EditText editPrecioCompra;
    private EditText editPrecio;
    private TextView txtMargen;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_agregar_producto);

        EditText editNombre = findViewById(R.id.edit_nombre_producto);
        editPrecioCompra = findViewById(R.id.edit_precio_compra);
        txtMargen = findViewById(R.id.txt_margen_calculado);
        editPrecio = findViewById(R.id.edit_precio_producto);
        EditText editSku = findViewById(R.id.edit_sku_producto);
        EditText editStockInicial = findViewById(R.id.edit_stock_inicial);
        Spinner spinnerDescuento = findViewById(R.id.spinner_descuento_max);
        Button btnGuardar = findViewById(R.id.btn_guardar_producto);

        android.text.TextWatcher watcherMargen = new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(android.text.Editable s) {
                actualizarMargen();
            }
        };
        editPrecioCompra.addTextChangedListener(watcherMargen);
        editPrecio.addTextChangedListener(watcherMargen);

        spinnerDescuento.setAdapter(new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item,
                new String[]{
                        getString(R.string.sin_descuento),
                        "5%",
                        "10%",
                        "15%"
                }));

        Bundle extras = getIntent().getExtras();
        if (extras != null && extras.containsKey(EXTRA_SKU_EDITAR)) {
            skuEditar = extras.getString(EXTRA_SKU_EDITAR);
        }

        boolean esEdicion = skuEditar != null;

        if (esEdicion) {
            setTitle(R.string.editar_producto);
            editNombre.setText(extras.getString(EXTRA_NOMBRE_ACTUAL, ""));
            editPrecio.setText(String.valueOf(extras.getDouble(EXTRA_PRECIO_ACTUAL, 0)));
            editSku.setText(skuEditar);
            editSku.setEnabled(false);
            editStockInicial.setVisibility(View.GONE);

            long descActual = extras.getLong(EXTRA_DESCUENTO_MAX_ACTUAL, 0);
            if (descActual == 5) spinnerDescuento.setSelection(1);
            else if (descActual == 10) spinnerDescuento.setSelection(2);
            else if (descActual == 15) spinnerDescuento.setSelection(3);
            else spinnerDescuento.setSelection(0);
        } else {
            setTitle(R.string.agregar_producto);
        }

        btnGuardar.setOnClickListener(v -> guardar(editNombre, editPrecio, editSku, editStockInicial, spinnerDescuento, esEdicion));
    }

    private void actualizarMargen() {
        double compra;
        try { compra = Double.parseDouble(editPrecioCompra.getText().toString()); } catch (NumberFormatException e) { compra = 0; }
        double base;
        try { base = Double.parseDouble(editPrecio.getText().toString()); } catch (NumberFormatException e) { base = 0; }

        if (compra <= 0 || base <= 0) {
            txtMargen.setText("");
            return;
        }

        double margen = base - compra;
        double porcentaje = (margen / compra) * 100;

        if (margen < 0) {
            txtMargen.setText(R.string.margen_negativo);
            txtMargen.setTextColor(androidx.core.content.ContextCompat.getColor(this, R.color.rojo_texto));
        } else {
            txtMargen.setText(getString(R.string.margen_calculado, margen, porcentaje));
            txtMargen.setTextColor(androidx.core.content.ContextCompat.getColor(this, R.color.verde_ok));
        }
    }

    private void guardar(EditText editNombre, EditText editPrecio, EditText editSku,
                          EditText editStockInicial, Spinner spinnerDescuento, boolean esEdicion) {
        String nombre = editNombre.getText().toString().trim();
        String precioTexto = editPrecio.getText().toString().trim();
        String precioCompraTexto = editPrecioCompra.getText().toString().trim();

        if (nombre.isEmpty() || precioTexto.isEmpty() || precioCompraTexto.isEmpty()) {
            Toast.makeText(this, R.string.completa_todos_los_campos, Toast.LENGTH_SHORT).show();
            return;
        }

        double precio, precioCompra;
        try {
            precio = Double.parseDouble(precioTexto);
            precioCompra = Double.parseDouble(precioCompraTexto);
        } catch (NumberFormatException e) {
            Toast.makeText(this, R.string.precio_invalido, Toast.LENGTH_SHORT).show();
            return;
        }

        if (precio <= 0 || precioCompra < 0) {
            Toast.makeText(this, R.string.precio_invalido, Toast.LENGTH_SHORT).show();
            return;
        }

        Button btnGuardar = findViewById(R.id.btn_guardar_producto);
        View progressGuardar = findViewById(R.id.progress_guardar);

        btnGuardar.setEnabled(false);
        progressGuardar.setVisibility(View.VISIBLE);

        int[] valores = {0, 5, 10, 15};
        long descuentoMax = valores[spinnerDescuento.getSelectedItemPosition()];

        InventarioRepository.SimpleCallback callback = new InventarioRepository.SimpleCallback() {
            @Override
            public void onExito() {
                progressGuardar.setVisibility(View.GONE);
                Toast.makeText(AgregarProductoActivity.this, R.string.guardado, Toast.LENGTH_SHORT).show();
                // Creado como distinto de los parecidos: que la revisión de duplicados no lo vuelva a juntar
                if (!esEdicion && idsParecidosConfirmados != null) {
                    String nuevoSku = editSku.getText().toString().trim();
                    new DuplicadosRepository().marcarDistintoDe(nuevoSku, idsParecidosConfirmados,
                            new DuplicadosRepository.SimpleCallback() {
                                @Override public void onExito() { }
                                @Override public void onError(String mensaje) {
                                    if (Config.DEBUG) Log.e("WP_PRODUCTO", "No se pudo marcar como distinto: " + mensaje);
                                }
                            });
                }
                finish();
            }
            @Override
            public void onError(String mensaje) {
                progressGuardar.setVisibility(View.GONE);
                btnGuardar.setEnabled(true);
                Toast.makeText(AgregarProductoActivity.this, mensaje, Toast.LENGTH_SHORT).show();
            }
        };

        if (esEdicion) {
            repository.actualizarProducto(skuEditar, nombre, precioCompra, precio, descuentoMax, callback);
        } else {
            String sku = editSku.getText().toString().trim();
            if (sku.isEmpty()) {
                progressGuardar.setVisibility(View.GONE);
                btnGuardar.setEnabled(true);
                Toast.makeText(this, R.string.sku_requerido, Toast.LENGTH_SHORT).show();
                return;
            }
            long stockInicial = parseLongSeguro(editStockInicial.getText().toString());
            if (sku.contains("/") || stockInicial < 0) {
                callback.onError(getString(R.string.producto_datos_invalidos));
                return;
            }
            verificarNombreDuplicado(nombre, sku, stockInicial,
                    () -> repository.crearProducto(sku, nombre, precioCompra, precio,
                            stockInicial, descuentoMax, callback),
                    () -> {
                        progressGuardar.setVisibility(View.GONE);
                        btnGuardar.setEnabled(true);
                    }, callback);
        }
    }

    /**
     * Antes de crear: si ya hay productos con el mismo nombre comparable (o una letra de
     * diferencia), se muestran para agregarles stock en vez de crear un duplicado.
     */
    private void verificarNombreDuplicado(String nombre, String sku, long stockInicial,
                                           Runnable crear, Runnable siCancela,
                                           InventarioRepository.SimpleCallback callback) {
        repository.consultarProductosActivos(new InventarioRepository.ProductosCallback() {
            @Override public void onCambio(List<ProductoInventario> productos) {
                if (isFinishing() || isDestroyed()) return;
                List<ProductoInventario> parecidos = DetectorDuplicados.parecidos(
                        nombre, productos, ProductoInventario::getNombre);
                if (parecidos.isEmpty()) {
                    crear.run();
                } else {
                    mostrarParecidos(nombre, sku, stockInicial, parecidos, crear, siCancela);
                }
            }

            @Override public void onError(Exception e) {
                if (isFinishing() || isDestroyed()) return;
                callback.onError(getString(R.string.error_verificar_nombre_producto));
            }
        });
    }

    private void mostrarParecidos(String nombre, String sku, long stockInicial,
                                  List<ProductoInventario> parecidos, Runnable crear, Runnable siCancela) {
        View vista = LayoutInflater.from(this).inflate(R.layout.dialog_productos_parecidos, null);
        ((TextView) vista.findViewById(R.id.txt_mensaje_parecidos))
                .setText(getString(R.string.parecidos_mensaje, nombre));
        LinearLayout contenedor = vista.findViewById(R.id.contenedor_parecidos);

        AlertDialog dialogo = new AlertDialog.Builder(this)
                .setTitle(R.string.parecidos_titulo)
                .setView(vista)
                .setNegativeButton(R.string.parecidos_es_distinto,
                        (d, w) -> confirmarDistinto(nombre, sku, parecidos, crear, siCancela))
                .setNeutralButton(R.string.cancelar, (d, w) -> siCancela.run())
                .setOnCancelListener(d -> siCancela.run())
                .create();

        for (ProductoInventario p : parecidos) {
            View fila = LayoutInflater.from(this).inflate(R.layout.item_producto_parecido, contenedor, false);
            ((TextView) fila.findViewById(R.id.txt_nombre_parecido)).setText(p.getNombre());
            ((TextView) fila.findViewById(R.id.txt_detalle_parecido)).setText(getString(
                    R.string.parecidos_detalle, p.getSku(), p.getStockAlmacen(), p.getPrecioBase()));
            fila.findViewById(R.id.btn_agregar_stock_parecido).setOnClickListener(v -> {
                dialogo.dismiss();
                DialogoStockBodega.mostrar(this, p, stockInicial,
                        cantidad -> {
                            Toast.makeText(this, getString(R.string.parecidos_stock_agregado, cantidad, p.getNombre()),
                                    Toast.LENGTH_LONG).show();
                            finish();
                        },
                        siCancela);
            });
            contenedor.addView(fila);
        }
        dialogo.show();
    }

    /** "Es un producto distinto": se confirma, se crea y se marca como distinto de los parecidos. */
    private void confirmarDistinto(String nombre, String sku, List<ProductoInventario> parecidos,
                                   Runnable crear, Runnable siCancela) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.parecidos_es_distinto)
                .setMessage(getString(R.string.parecidos_confirmar_distinto, nombre, sku))
                .setPositiveButton(R.string.parecidos_crear, (d, w) -> {
                    idsParecidosConfirmados = new ArrayList<>();
                    for (ProductoInventario p : parecidos) idsParecidosConfirmados.add(p.getSku());
                    crear.run();
                })
                .setNegativeButton(R.string.volver, (d, w) -> siCancela.run())
                .setOnCancelListener(d -> siCancela.run())
                .show();
    }

    private long parseLongSeguro(String texto) {
        try { return Long.parseLong(texto); } catch (NumberFormatException e) { return 0; }
    }
}
