package com.nexbytes.wpfacturaciondemo.emulador;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.CARRITO_1;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.CARRITO_2;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.admin;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.SpinnerAdapter;

import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.FragmentActivity;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.RouterActivity;
import com.nexbytes.wpfacturaciondemo.SessionManager;
import com.nexbytes.wpfacturaciondemo.admin.AdminHomeActivity;
import com.nexbytes.wpfacturaciondemo.admin.EnviarACarritoDialogFragment;
import com.nexbytes.wpfacturaciondemo.inventario.ProductoInventario;

import org.junit.After;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * F7: el selector de Enviar a carrito se arma dos veces; la segunda, con los "(tiene N)". El
 * carrito elegido entre las dos no debe perderse, y la confirmación nombra el carrito real.
 */
@RunWith(AndroidJUnit4.class)
public class SelectorCarritoTest {

    private static final long ESPERA_MS = 20_000;
    private static final int INTENTOS = 10;
    private static final String SKU = "SEL";
    private static final String NOMBRE = "Raqueta Selector";

    private final Instrumentation instrumentacion = InstrumentationRegistry.getInstrumentation();
    private FragmentActivity home;

    @BeforeClass
    public static void prepararUsuarios() throws Exception {
        BancoPruebas.preparar();
    }

    @Before
    public void base() throws Exception {
        BancoPruebas.reiniciar();
        BancoPruebas.producto(SKU, NOMBRE, 10);
        // Con stock en los dos carritos, la segunda carga se reconoce por el "(tiene N)"
        stockEnCarrito(CARRITO_1, 2);
        stockEnCarrito(CARRITO_2, 1);
        BancoPruebas.iniciarSesionEnApp(admin);
        SessionManager.getInstance().iniciarSesion(admin.uid, admin.rol, admin.nombre, null);
        Context contexto = instrumentacion.getTargetContext();
        contexto.startActivity(new Intent(contexto, RouterActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        esperarHasta("abrir la Home del admin", () -> enHiloPrincipal(SelectorCarritoTest::actual) instanceof AdminHomeActivity);
        home = (FragmentActivity) enHiloPrincipal(SelectorCarritoTest::actual);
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
    public void elCarritoElegidoSobreviveALaSegundaCarga() throws Exception {
        EnviarACarritoDialogFragment dialogo = abrirConCarritoDosElegidoAntesDeLaSegundaCarga();

        Spinner selector = selector(dialogo);
        String elegido = enHiloPrincipal(() -> String.valueOf(selector.getSelectedItem()));
        assertTrue("Quedó elegido: " + elegido, elegido.startsWith("Carrito Dos"));

        // La confirmación nombra el carrito al que de verdad se enviará
        instrumentacion.runOnMainSync(() -> {
            AlertDialog alerta = (AlertDialog) dialogo.getDialog();
            ((EditText) alerta.findViewById(R.id.edit_cantidad_enviar)).setText("3");
            alerta.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        });
        onView(withText("¿Enviar 3 de " + NOMBRE + " (Cód. " + SKU + ") a Carrito Dos?")).inRoot(isDialog()).check(matches(isDisplayed()));
        onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click());

        esperarHasta("enviar al carrito 2", () -> leer(() -> Estado.carrito(CARRITO_2, SKU)) == 4L);
        assertEquals(2L, (long) leer(() -> Estado.carrito(CARRITO_1, SKU)));
        assertEquals(7L, (long) leer(() -> Estado.maestro(SKU)));
    }

    // ---------------------------------------------------------------- apoyo

    /**
     * Abre el diálogo y elige el carrito 2 en cuanto aparece la primera lista, en el mismo paso del
     * hilo principal: los "(tiene N)" llegan después. Si ya habían llegado, se repite.
     */
    private EnviarACarritoDialogFragment abrirConCarritoDosElegidoAntesDeLaSegundaCarga() throws Exception {
        ProductoInventario producto = ProductoInventario.desde(EntornoEmulador.esperar(
                FirebaseFirestore.getInstance().collection("inventario_maestro").document(SKU).get()));
        for (int intento = 1; intento <= INTENTOS; intento++) {
            EnviarACarritoDialogFragment dialogo = EnviarACarritoDialogFragment.newInstance(producto);
            instrumentacion.runOnMainSync(() -> dialogo.show(home.getSupportFragmentManager(), "enviar"));
            AtomicReference<SpinnerAdapter> primera = new AtomicReference<>();
            AtomicReference<Boolean> tarde = new AtomicReference<>(false);
            long limite = SystemClock.elapsedRealtime() + ESPERA_MS;
            while (primera.get() == null && !tarde.get()) {
                assertTrue("No cargó la lista de carritos", SystemClock.elapsedRealtime() < limite);
                instrumentacion.runOnMainSync(() -> {
                    if (dialogo.getDialog() == null) return;
                    Spinner selector = selector(dialogo);
                    SpinnerAdapter adaptador = selector.getAdapter();
                    if (adaptador == null || adaptador.getCount() < 2) return;
                    if (String.valueOf(adaptador.getItem(0)).contains("tiene")) {
                        tarde.set(true);
                        return;
                    }
                    selector.setSelection(1, false);
                    primera.set(adaptador);
                });
                SystemClock.sleep(2);
            }
            if (primera.get() != null) {
                Spinner selector = selector(dialogo);
                esperarHasta("la segunda carga", () -> enHiloPrincipal(() -> selector.getAdapter() != primera.get()));
                BancoPruebas.reportar("F7: carrito elegido antes de la segunda carga", "sigue el carrito 2",
                        "intento " + intento + ": " + enHiloPrincipal(() -> String.valueOf(selector.getSelectedItem())), "OK");
                return dialogo;
            }
            instrumentacion.runOnMainSync(dialogo::dismiss);
            instrumentacion.waitForIdleSync();
        }
        throw new AssertionError("En " + INTENTOS + " intentos los \"(tiene N)\" llegaron antes de poder elegir");
    }

    private static Spinner selector(EnviarACarritoDialogFragment dialogo) {
        return dialogo.getDialog().findViewById(R.id.spinner_carrito_destino);
    }

    private static void stockEnCarrito(String carritoId, long cantidad) throws Exception {
        Map<String, Object> stock = new HashMap<>();
        stock.put("nombre_producto", NOMBRE);
        stock.put("precio_base_congelado", BancoPruebas.PRECIO);
        stock.put("precio_compra_congelado", BancoPruebas.PRECIO * 0.6);
        stock.put("cantidad_disponible", cantidad);
        stock.put("descuento_max", 0L);
        BancoPruebas.crear("carritos/" + carritoId + "/stock", SKU, stock);
    }

    private interface Lectura<T> {
        T leer() throws Exception;
    }

    private static <T> T leer(Lectura<T> lectura) {
        try {
            return lectura.leer();
        } catch (Exception e) {
            throw new AssertionError(e);
        }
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
