package com.nexbytes.wpfacturaciondemo.admin;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.ActionBarDrawerToggle;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;

import com.google.android.material.navigation.NavigationView;
import com.nexbytes.wpfacturaciondemo.AuthHelper;
import com.nexbytes.wpfacturaciondemo.CambiarPinActivity;
import com.nexbytes.wpfacturaciondemo.LoginActivity;
import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.RouterActivity;
import com.nexbytes.wpfacturaciondemo.SessionManager;
import com.nexbytes.wpfacturaciondemo.corte.HistorialFragment;
import com.nexbytes.wpfacturaciondemo.corte.ProductosVendidosFragment;
import com.nexbytes.wpfacturaciondemo.corte.VentasPorVendedorFragment;
import com.nexbytes.wpfacturaciondemo.util.ManejaBack;
import com.nexbytes.wpfacturaciondemo.vendedor.MiHistorialFragment;
import com.nexbytes.wpfacturaciondemo.vendedor.VenderFragment;

public class AdminHomeActivity extends AppCompatActivity
        implements NavigationView.OnNavigationItemSelectedListener {

    private DrawerLayout drawerLayout;
    private String tituloActual = "Inventario";
    private static final String PANTALLA_INICIAL = "Inventario";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        if (!SessionManager.getInstance().haySesionActiva()) {
            super.onCreate(null);
            RouterActivity.recuperarSesion(this);
            return;
        }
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

        if (savedInstanceState == null) {
            navView.setCheckedItem(R.id.nav_inventario);
            abrirFragment(new InventarioFragment(), "Inventario");
        } else {
            restaurarPantalla(getSupportFragmentManager());
        }
    }

    @Override
    public boolean onNavigationItemSelected(@NonNull MenuItem item) {
        int id = item.getItemId();

        if (id == R.id.nav_inventario) {
            abrirFragment(new InventarioFragment(), getString(R.string.inventario));
        } else if (id == R.id.nav_catalogo_web) {
            SessionManager session = SessionManager.getInstance();
            if (!session.haySesionActiva() || !"ADMIN".equals(session.getRol())) {
                Toast.makeText(this, R.string.error_sin_permisos, Toast.LENGTH_SHORT).show();
                drawerLayout.closeDrawers();
                return false;
            }
            abrirFragment(new CatalogoPublicoFragment(), getString(R.string.catalogo_web_titulo));
        } else if (id == R.id.nav_carritos) {
            abrirFragment(new CarritosFragment(), getString(R.string.carritos));
        } else if (id == R.id.nav_vender_admin) {
            abrirFragment(new VenderFragment(), getString(R.string.vender));
        } else if (id == R.id.nav_mis_ventas_admin) {
            abrirFragment(new MiHistorialFragment(), getString(R.string.mis_ventas));
        } else if (id == R.id.nav_corte_diario) {
            abrirFragment(new CorteDiarioFragment(), getString(R.string.corte_diario));
        } else if (id == R.id.nav_historial) {
            abrirFragment(new HistorialFragment(), getString(R.string.historial_ventas));
        } else if (id == R.id.nav_ventas_vendedor) {
            abrirFragment(new VentasPorVendedorFragment(), getString(R.string.ventas_por_vendedor));
        } else if (id == R.id.nav_productos_vendidos) {
            abrirFragment(new ProductosVendidosFragment(), getString(R.string.productos_mas_vendidos));
        } else if (id == R.id.nav_bitacora) {
            abrirFragment(PanelBitacoraFragment.newInstance(PanelBitacoraFragment.CUADRE, null, null),
                    getString(R.string.bitacora_titulo));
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

    /**
     * Abre la Bitácora de stock, opcionalmente filtrada por un producto o un carrito (accesos desde
     * el inventario y el detalle de un carrito). Solo ADMIN: esta Home solo la abre un admin.
     */
    public void abrirBitacora(@Nullable String productoId, @Nullable String carritoId) {
        if (!SessionManager.getInstance().esAdmin()) return;
        NavigationView navView = findViewById(R.id.nav_view_admin);
        navView.setCheckedItem(R.id.nav_bitacora);
        // Desde la Home o el menú, el cuadre; desde un producto o un carrito, sus movimientos
        int pestana = productoId == null && carritoId == null ? PanelBitacoraFragment.CUADRE : PanelBitacoraFragment.MOVIMIENTOS;
        abrirFragment(PanelBitacoraFragment.newInstance(pestana, productoId, carritoId), getString(R.string.bitacora_titulo));
    }

    /** Navegación desde el drawer: se apila para poder volver. */
    private void abrirFragment(Fragment fragment, String titulo) {
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle(titulo);
        }
        tituloActual = titulo;

        getSupportFragmentManager().beginTransaction()
                .replace(R.id.contenedor_fragment, fragment)
                .addToBackStack(titulo)
                .commit();
    }

    private void cerrarSesion() {
        new AuthHelper().cerrarSesion();
        Intent intent = new Intent(this, LoginActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    @SuppressLint("MissingSuperCall")
    @Override
    public void onBackPressed() {
        if (drawerLayout.isDrawerOpen(GravityCompat.START)) {
            drawerLayout.closeDrawer(GravityCompat.START);
            return;
        }

        // ¿El fragment actual quiere manejar el back? (ej. Corte con filtro activo)
        Fragment actual = getSupportFragmentManager().findFragmentById(R.id.contenedor_fragment);
        if (actual instanceof ManejaBack && ((ManejaBack) actual).onBackPresionado()) {
            return;
        }

        FragmentManager fm = getSupportFragmentManager();

        if (fm.getBackStackEntryCount() > 1) {
            fm.popBackStackImmediate();
            restaurarPantalla(fm);
            return;
        }

        // Solo queda la pantalla inicial: confirmar salida
        confirmarSalida();
    }

    private void restaurarPantalla(FragmentManager fm) {
        if (fm.getBackStackEntryCount() == 0) return;

        String titulo = fm.getBackStackEntryAt(fm.getBackStackEntryCount() - 1).getName();
        if (titulo == null) return;

        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle(titulo);
        }
        tituloActual = titulo;
        marcarItemDrawer(titulo);
    }

    private void marcarItemDrawer(String titulo) {
        NavigationView navView = findViewById(R.id.nav_view_admin);
        Menu menu = navView.getMenu();
        for (int i = 0; i < menu.size(); i++) {
            MenuItem item = menu.getItem(i);
            if (item.getTitle() != null && item.getTitle().toString().equals(titulo)) {
                navView.setCheckedItem(item.getItemId());
                return;
            }
        }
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
