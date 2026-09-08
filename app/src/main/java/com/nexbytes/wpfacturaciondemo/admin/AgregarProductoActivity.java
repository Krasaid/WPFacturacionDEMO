package com.nexbytes.wpfacturaciondemo.admin;

import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.inventario.InventarioRepository;
import com.nexbytes.wpfacturaciondemo.util.InsetsUtils;

public class AgregarProductoActivity extends AppCompatActivity {

    public static final String EXTRA_SKU_EDITAR = "sku_editar";
    public static final String EXTRA_NOMBRE_ACTUAL = "nombre_actual";
    public static final String EXTRA_PRECIO_ACTUAL = "precio_actual";
    public static final String EXTRA_DESCUENTO_MAX_ACTUAL = "descuento_max_actual";

    private final InventarioRepository repository = new InventarioRepository();
    private String skuEditar; // null = modo crear

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_agregar_producto);
        InsetsUtils.aplicarInsetsCompletos(findViewById(android.R.id.content));

        EditText editNombre = findViewById(R.id.edit_nombre_producto);
        EditText editPrecio = findViewById(R.id.edit_precio_producto);
        EditText editSku = findViewById(R.id.edit_sku_producto);
        EditText editStockInicial = findViewById(R.id.edit_stock_inicial);
        Spinner spinnerDescuento = findViewById(R.id.spinner_descuento_max);
        Button btnGuardar = findViewById(R.id.btn_guardar_producto);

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

    private void guardar(EditText editNombre, EditText editPrecio, EditText editSku,
                          EditText editStockInicial, Spinner spinnerDescuento, boolean esEdicion) {
        String nombre = editNombre.getText().toString().trim();
        String precioTexto = editPrecio.getText().toString().trim();

        if (nombre.isEmpty() || precioTexto.isEmpty()) {
            Toast.makeText(this, R.string.completa_todos_los_campos, Toast.LENGTH_SHORT).show();
            return;
        }

        double precio;
        try {
            precio = Double.parseDouble(precioTexto);
        } catch (NumberFormatException e) {
            Toast.makeText(this, R.string.precio_invalido, Toast.LENGTH_SHORT).show();
            return;
        }

        if (precio <= 0) {
            Toast.makeText(this, R.string.precio_invalido, Toast.LENGTH_SHORT).show();
            return;
        }

        int[] valores = {0, 5, 10, 15};
        long descuentoMax = valores[spinnerDescuento.getSelectedItemPosition()];

        InventarioRepository.SimpleCallback callback = new InventarioRepository.SimpleCallback() {
            @Override
            public void onExito() {
                Toast.makeText(AgregarProductoActivity.this, R.string.guardado, Toast.LENGTH_SHORT).show();
                finish();
            }
            @Override
            public void onError(String mensaje) {
                Toast.makeText(AgregarProductoActivity.this, mensaje, Toast.LENGTH_SHORT).show();
            }
        };

        if (esEdicion) {
            repository.actualizarProducto(skuEditar, nombre, precio, descuentoMax, callback);
        } else {
            String sku = editSku.getText().toString().trim();
            if (sku.isEmpty()) {
                Toast.makeText(this, R.string.sku_requerido, Toast.LENGTH_SHORT).show();
                return;
            }
            long stockInicial = parseLongSeguro(editStockInicial.getText().toString());
            repository.crearProducto(sku, nombre, precio, stockInicial, descuentoMax, callback);
        }
    }

    private long parseLongSeguro(String texto) {
        try { return Long.parseLong(texto); } catch (NumberFormatException e) { return 0; }
    }
}