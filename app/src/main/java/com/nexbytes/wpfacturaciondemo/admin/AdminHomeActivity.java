package com.nexbytes.wpfacturaciondemo.admin;

import android.content.Intent;
import android.os.Bundle;
import android.view.MenuItem;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBarDrawerToggle;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.fragment.app.Fragment;

import com.google.android.material.navigation.NavigationView;
import com.nexbytes.wpfacturaciondemo.AuthHelper;
import com.nexbytes.wpfacturaciondemo.CambiarPinActivity;
import com.nexbytes.wpfacturaciondemo.LoginActivity;
import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.vendedor.MisFacturasFragment;
import com.nexbytes.wpfacturaciondemo.vendedor.VenderFragment;

public class AdminHomeActivity extends AppCompatActivity
        implements NavigationView.OnNavigationItemSelectedListener {

    private DrawerLayout drawerLayout;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_home);

        Toolbar toolbar = findViewById(R.id.toolbar_admin);
        setSupportActionBar(toolbar);

        drawerLayout = findViewById(R.id.drawer_layout);
        NavigationView navView = findViewById(R.id.nav_view_admin);
        navView.setNavigationItemSelectedListener(this);

        ActionBarDrawerToggle toggle = new ActionBarDrawerToggle(
                this, drawerLayout, toolbar, R.string.abrir_menu, R.string.cerrar_menu);
        drawerLayout.addDrawerListener(toggle);
        toggle.syncState();

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (drawerLayout != null && drawerLayout.isDrawerOpen(GravityCompat.START)) {
                    drawerLayout.closeDrawer(GravityCompat.START);
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });

        if (savedInstanceState == null) {
            navView.setCheckedItem(R.id.nav_inventario);
            abrirFragment(new InventarioFragment(), getString(R.string.inventario));
        }
    }

    @Override
    public boolean onNavigationItemSelected(@NonNull MenuItem item) {
        int id = item.getItemId();

        if (id == R.id.nav_inventario) {
            abrirFragment(new InventarioFragment(), getString(R.string.inventario));
        } else if (id == R.id.nav_carritos) {
            abrirFragment(new CarritosFragment(), getString(R.string.carritos));
        } else if (id == R.id.nav_vender_admin) {
            abrirFragment(new VenderFragment(), getString(R.string.vender));
        } else if (id == R.id.nav_mis_ventas_admin) {
            abrirFragment(new MisFacturasFragment(), getString(R.string.mis_ventas));
        } else if (id == R.id.nav_corte_diario) {
            abrirFragment(new CorteDiarioFragment(), getString(R.string.corte_diario));
        } else if (id == R.id.nav_usuarios) {
            abrirFragment(new UsuariosFragment(), getString(R.string.usuarios));
        } else if (id == R.id.nav_config_recibo) {
            abrirFragment(new ConfigReciboFragment(), getString(R.string.configurar_recibo));
        } else if (id == R.id.nav_cambiar_pin) {
            Intent intent = new Intent(this, CambiarPinActivity.class);
            intent.putExtra(CambiarPinActivity.EXTRA_VOLUNTARIO, true);
            startActivity(intent);
            return true;
        } else if (id == R.id.nav_cerrar_sesion) {
            cerrarSesion();
            return true;
        }

        drawerLayout.closeDrawers();
        return true;
    }

    private void abrirFragment(Fragment fragment, String titulo) {
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle(titulo);
        }
        getSupportFragmentManager().beginTransaction()
                .replace(R.id.contenedor_fragment, fragment)
                .commit();
    }

    private void cerrarSesion() {
        new AuthHelper().cerrarSesion();
        Intent intent = new Intent(this, LoginActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}