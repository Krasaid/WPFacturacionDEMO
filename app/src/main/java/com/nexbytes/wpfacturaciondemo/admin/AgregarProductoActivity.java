package com.nexbytes.wpfacturaciondemo.admin;

import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AlertDialog;

import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.inventario.InventarioRepository;
import com.nexbytes.wpfacturaciondemo.inventario.ProductoInventario;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;

public class AgregarProductoActivity extends AppCompatActivity {

    public static final String EXTRA_SKU_EDITAR = "sku_editar";
    public static final String EXTRA_NOMBRE_ACTUAL = "nombre_actual";
    public static final String EXTRA_PRECIO_ACTUAL = "precio_actual";
    public static final String EXTRA_DESCUENTO_MAX_ACTUAL = "descuento_max_actual";

    private final InventarioRepository repository = new InventarioRepository();
    private String skuEditar; // null = modo crear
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
            verificarNombreDuplicado(nombre,
                    () -> repository.crearProducto(sku, nombre, precioCompra, precio,
                            stockInicial, descuentoMax, callback),
                    () -> {
                        progressGuardar.setVisibility(View.GONE);
                        btnGuardar.setEnabled(true);
                    }, callback);
        }
    }

    private void verificarNombreDuplicado(String nombre, Runnable siContinua,
                                           Runnable siCancela,
                                           InventarioRepository.SimpleCallback callback) {
        repository.consultarProductosActivos(new InventarioRepository.ProductosCallback() {
            @Override public void onCambio(List<ProductoInventario> productos) {
                if (isFinishing() || isDestroyed()) return;
                String normalizado = normalizar(nombre);
                for (ProductoInventario producto : productos) {
                    if (normalizar(producto.getNombre()).equals(normalizado)) {
                        new AlertDialog.Builder(AgregarProductoActivity.this)
                                .setTitle(R.string.producto_similar_titulo)
                                .setMessage(getString(R.string.producto_similar_mensaje,
                                        producto.getNombre(), producto.getSku()))
                                .setPositiveButton(R.string.crear_de_todos_modos,
                                        (dialog, which) -> siContinua.run())
                                .setNegativeButton(R.string.cancelar,
                                        (dialog, which) -> siCancela.run())
                                .setOnCancelListener(dialog -> siCancela.run())
                                .show();
                        return;
                    }
                }
                siContinua.run();
            }

            @Override public void onError(Exception e) {
                if (isFinishing() || isDestroyed()) return;
                callback.onError(getString(R.string.error_verificar_nombre_producto));
            }
        });
    }

    private static String normalizar(String texto) {
        if (texto == null) return "";
        return Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
                .toLowerCase(Locale.ROOT).trim().replaceAll("\\s+", " ");
    }

    private long parseLongSeguro(String texto) {
        try { return Long.parseLong(texto); } catch (NumberFormatException e) { return 0; }
    }
}
