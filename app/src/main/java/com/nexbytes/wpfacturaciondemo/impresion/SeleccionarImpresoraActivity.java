package com.nexbytes.wpfacturaciondemo.impresion;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.nexbytes.wpfacturaciondemo.R;

import java.util.ArrayList;
import java.util.List;

public class SeleccionarImpresoraActivity extends AppCompatActivity {

    public static final String EXTRA_MAC_SELECCIONADA = "mac_seleccionada";

    private final ActivityResultLauncher<String> solicitarPermiso =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), concedido -> {
                if (concedido) {
                    cargarDispositivosEmparejados();
                } else {
                    Toast.makeText(this, R.string.permiso_bluetooth_requerido, Toast.LENGTH_LONG).show();
                    finish();
                }
            });

    private RecyclerView recyclerView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_seleccionar_impresora);

        Toolbar toolbar = findViewById(R.id.toolbar_seleccionar_impresora);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        recyclerView = findViewById(R.id.recycler_dispositivos);
        recyclerView.setLayoutManager(new LinearLayoutManager(this));

        if (PermisosBluetooth.tienePermisoConectar(this)) {
            cargarDispositivosEmparejados();
        } else {
            solicitarPermiso.launch(PermisosBluetooth.permisoRequerido());
        }
    }

    @SuppressLint("MissingPermission") // ya se validó el permiso antes de llegar aquí
    private void cargarDispositivosEmparejados() {
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter == null) {
            Toast.makeText(this, R.string.bluetooth_no_disponible, Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        List<BluetoothDevice> dispositivos = new ArrayList<>(adapter.getBondedDevices());
        if (dispositivos.isEmpty()) {
            Toast.makeText(this, R.string.sin_dispositivos_emparejados, Toast.LENGTH_LONG).show();
        }

        recyclerView.setAdapter(new DispositivoBluetoothAdapter(dispositivos, this::seleccionarDispositivo));
    }

    @SuppressLint("MissingPermission")
    private void seleccionarDispositivo(BluetoothDevice device) {
        PreferenciasImpresora.guardarMac(this, device.getAddress());

        Intent resultado = new Intent();
        resultado.putExtra(EXTRA_MAC_SELECCIONADA, device.getAddress());
        setResult(RESULT_OK, resultado);
        finish();
    }

    @Override
    public boolean onSupportNavigateUp() {
        getOnBackPressedDispatcher().onBackPressed();
        return true;
    }
}