package com.nexbytes.wpfacturaciondemo.emulador;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.doesNotExist;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isPlatformPopup;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.CARRITO_1;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.admin;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.reportar;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.vendedor1;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.Menu;
import android.widget.TextView;

import androidx.fragment.app.FragmentActivity;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;

import com.google.android.material.navigation.NavigationView;
import com.google.firebase.auth.FirebaseAuth;
import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.RouterActivity;
import com.nexbytes.wpfacturaciondemo.SessionManager;
import com.nexbytes.wpfacturaciondemo.admin.AdminHomeActivity;
import com.nexbytes.wpfacturaciondemo.admin.DetalleCarritoFragment;
import com.nexbytes.wpfacturaciondemo.vendedor.VendedorHomeActivity;

import org.junit.After;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Collection;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** Accesos a la Bitácora de stock: el admin los ve y abren el panel; el vendedor no tiene ninguno. */
@RunWith(AndroidJUnit4.class)
public class AccesoBitacoraTest {

    private static final long ESPERA_MS = 20_000;
    private static final String SKU = "ACC";
    private static final String NOMBRE = "Raqueta Acceso";

    private final Instrumentation instrumentacion = InstrumentationRegistry.getInstrumentation();
    private Activity home;

    @BeforeClass
    public static void prepararUsuarios() throws Exception {
        BancoPruebas.preparar();
    }

    @Before
    public void base() throws Exception {
        BancoPruebas.reiniciar();
        BancoPruebas.producto(SKU, NOMBRE, 10);
    }

    @After
    public void limpiar() {
        instrumentacion.runOnMainSync(() -> {
            if (home != null) home.finish();
        });
        SessionManager.getInstance().limpiarSesion();
        FirebaseAuth.getInstance().signOut();
    }

    @Test
    public void elAdminVeLaBitacoraYLaAbreDesdeLosTresAccesos() throws Exception {
        abrirHome(admin, null);
        assertTrue(home instanceof AdminHomeActivity);

        // En la navegación principal, junto a Inventario y Carritos
        Menu menu = enHiloPrincipal(() -> ((NavigationView) home.findViewById(R.id.nav_view_admin)).getMenu());
        assertTrue(menu.findItem(R.id.nav_bitacora).isVisible());
        assertEquals(R.id.nav_carritos, menu.getItem(indice(menu, R.id.nav_bitacora) - 1).getItemId());

        // 1. Tarjeta en la Home, sin abrir ningún menú
        onView(withId(R.id.card_bitacora_inicio)).check(matches(isDisplayed()));
        onView(withId(R.id.card_bitacora_inicio)).perform(click());
        // Abre en la pestaña Cuadre
        esperarHasta("abrir el cuadre", () -> enHiloPrincipal(() -> {
            Activity a = actual();
            return a != null && a.findViewById(R.id.spinner_lugar_cuadre) != null
                    && a.findViewById(R.id.spinner_lugar_cuadre).isShown();
        }));
        pressBack();

        // 2. Menú del producto en el inventario: "Ver movimientos"
        esperarHasta("ver el producto en el inventario", () -> enHiloPrincipal(() -> {
            RecyclerView lista = home.findViewById(R.id.recycler_inventario);
            return lista != null && lista.findViewHolderForAdapterPosition(0) != null;
        }));
        instrumentacion.runOnMainSync(() -> ((RecyclerView) home.findViewById(R.id.recycler_inventario))
                .findViewHolderForAdapterPosition(0).itemView.findViewById(R.id.btn_menu_producto).performClick());
        onView(withText(R.string.bitacora_ver_movimientos)).inRoot(isPlatformPopup()).perform(click());
        esperarPanel();
        assertTrue(texto(R.id.txt_resumen_filtros), texto(R.id.txt_resumen_filtros).contains(NOMBRE + " (Cód. " + SKU + ")"));
        assertEquals(home.getString(R.string.bitacora_filtros_activos, 1), texto(R.id.chip_filtros_bitacora));

        // 3. Detalle de un carrito: "Movimientos de este carrito"
        instrumentacion.runOnMainSync(() -> ((FragmentActivity) home).getSupportFragmentManager().beginTransaction()
                .replace(R.id.contenedor_fragment, DetalleCarritoFragment.newInstance(CARRITO_1, "Carrito Uno"))
                .addToBackStack(null)
                .commit());
        onView(withText(R.string.bitacora_movimientos_carrito)).perform(click());
        esperarPanel();
        assertTrue(texto(R.id.txt_resumen_filtros), texto(R.id.txt_resumen_filtros).contains("Carrito Uno"));
        reportar("Bitácora: accesos del admin", "menú, tarjeta de inicio, producto y carrito", "los cuatro abren el panel", "OK");
    }

    @Test
    public void elVendedorNoVeNingunAcceso() throws Exception {
        vendedor1.usarCarrito(CARRITO_1);
        abrirHome(vendedor1, CARRITO_1);
        assertTrue(String.valueOf(home), home instanceof VendedorHomeActivity);
        onView(withId(R.id.card_bitacora_inicio)).check(doesNotExist());
        onView(withText(R.string.bitacora_titulo)).check(doesNotExist());
        onView(withText(R.string.bitacora_ver_movimientos)).check(doesNotExist());
        onView(withText(R.string.bitacora_movimientos_carrito)).check(doesNotExist());
        reportar("Bitácora: vendedor", "sin accesos", "ninguno visible", "OK");
    }

    // ---------------------------------------------------------------- apoyo

    private void abrirHome(Actor actor, String carritoId) throws Exception {
        BancoPruebas.iniciarSesionEnApp(actor);
        SessionManager.getInstance().iniciarSesion(actor.uid, actor.rol, actor.nombre, carritoId);
        Context contexto = instrumentacion.getTargetContext();
        contexto.startActivity(new Intent(contexto, RouterActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        esperarHasta("abrir la Home", () -> {
            Activity a = enHiloPrincipal(AccesoBitacoraTest::actual);
            return a instanceof AdminHomeActivity || a instanceof VendedorHomeActivity;
        });
        home = enHiloPrincipal(AccesoBitacoraTest::actual);
    }

    private void esperarPanel() {
        esperarHasta("abrir la Bitácora de stock", () -> enHiloPrincipal(() -> {
            Activity a = actual();
            return a != null && a.findViewById(R.id.chip_filtros_bitacora) != null
                    && a.findViewById(R.id.chip_filtros_bitacora).isShown();
        }));
        instrumentacion.waitForIdleSync();
    }

    private String texto(int id) {
        return enHiloPrincipal(() -> String.valueOf(((TextView) actual().findViewById(id)).getText()));
    }

    private static int indice(Menu menu, int id) {
        for (int i = 0; i < menu.size(); i++) if (menu.getItem(i).getItemId() == id) return i;
        throw new AssertionError("No está en el menú: " + id);
    }

    private void esperarHasta(String caso, BooleanSupplier condicion) {
        long limite = SystemClock.elapsedRealtime() + ESPERA_MS;
        while (!condicion.getAsBoolean()) {
            assertTrue("No se logró " + caso, SystemClock.elapsedRealtime() < limite);
            SystemClock.sleep(100);
        }
    }

    private <T> T enHiloPrincipal(Supplier<T> lectura) {
        AtomicReference<T> valor = new AtomicReference<>();
        instrumentacion.runOnMainSync(() -> valor.set(lectura.get()));
        return valor.get();
    }

    private static Activity actual() {
        Collection<Activity> resumidas = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED);
        return resumidas.isEmpty() ? null : resumidas.iterator().next();
    }
}
