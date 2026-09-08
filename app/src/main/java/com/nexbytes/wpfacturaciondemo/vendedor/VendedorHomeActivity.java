package com.nexbytes.wpfacturaciondemo.vendedor;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.fragment.app.Fragment;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.nexbytes.wpfacturaciondemo.AuthHelper;
import com.nexbytes.wpfacturaciondemo.CambiarPinActivity;
import com.nexbytes.wpfacturaciondemo.LoginActivity;
import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.util.InsetsUtils;

public class VendedorHomeActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_vendedor_home);
        InsetsUtils.aplicarInsetsTeclado(findViewById(android.R.id.content));

        Toolbar toolbar = findViewById(R.id.toolbar_vendedor);
        setSupportActionBar(toolbar);

        BottomNavigationView bottomNav = findViewById(R.id.bottom_nav_vendedor);
        bottomNav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_vender) {
                abrirFragment(new VenderFragment(), getString(R.string.vender));
            } else if (id == R.id.nav_mi_carrito) {
                abrirFragment(new MiCarritoFragment(), getString(R.string.mi_carrito));
            } else if (id == R.id.nav_mis_facturas) {
                abrirFragment(new MisFacturasFragment(), getString(R.string.mis_facturas));
            } else if (id == R.id.nav_mi_corte) {
                abrirFragment(new MiCorteFragment(), getString(R.string.mi_corte));
            }
            return true;
        });

        if (savedInstanceState == null) {
            abrirFragment(new VenderFragment(), getString(R.string.vender));
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_vendedor_toolbar, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_cerrar_sesion) {
            cerrarSesion();
            return true;
        } else if (id == R.id.action_cambiar_impresora) {
            cambiarImpresora();
            return true;
        } else if (id == R.id.action_cambiar_pin) {
            Intent intent = new Intent(this, CambiarPinActivity.class);
            intent.putExtra(CambiarPinActivity.EXTRA_VOLUNTARIO, true);
            startActivity(intent);
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void cambiarImpresora() {
        com.nexbytes.wpfacturaciondemo.impresion.PreferenciasImpresora.guardarMac(this, null);
        startActivity(new Intent(this, com.nexbytes.wpfacturaciondemo.impresion.SeleccionarImpresoraActivity.class));
    }

    private void abrirFragment(Fragment fragment, String titulo) {
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle(titulo);
        }
        getSupportFragmentManager().beginTransaction()
                .replace(R.id.contenedor_fragment_vendedor, fragment)
                .commit();
    }

    private void cerrarSesion() {
        new AuthHelper().cerrarSesion();
        Intent intent = new Intent(this, LoginActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    @Override
    public void onBackPressed() {
        Fragment actual = getSupportFragmentManager()
                .findFragmentById(R.id.contenedor_fragment_vendedor);

        if (actual instanceof VenderFragment && ((VenderFragment) actual).tieneTicketPendiente()) {
            new AlertDialog.Builder(this)
                    .setTitle(R.string.ticket_pendiente_titulo)
                    .setMessage(R.string.ticket_pendiente_mensaje)
                    .setPositiveButton(R.string.salir, (d, w) -> finish())
                    .setNegativeButton(R.string.seguir_vendiendo, null)
                    .show();
            return;
        }

        confirmarSalida();
    }

    private void confirmarSalida() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.salir_app_titulo)
                .setMessage(R.string.salir_app_mensaje)
                .setPositiveButton(R.string.salir, (dialog, which) -> finish())
                .setNegativeButton(R.string.cancelar, null)
                .show();
    }
}