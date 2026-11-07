package com.nexbytes.wpfacturaciondemo.emulador;

import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.CARRITO_1;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.admin;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.inactivo;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.vendedor1;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Application;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentActivity;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Source;
import com.nexbytes.wpfacturaciondemo.LoginActivity;
import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.RouterActivity;
import com.nexbytes.wpfacturaciondemo.SessionManager;
import com.nexbytes.wpfacturaciondemo.admin.AdminHomeActivity;
import com.nexbytes.wpfacturaciondemo.vendedor.VendedorHomeActivity;

import org.junit.After;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Home recreada con la sesión vacía, como tras morir el proceso. recreate() conserva el estado
 * guardado, así que Android intenta restaurar los fragments igual que en el caso real.
 */
@RunWith(AndroidJUnit4.class)
public class SesionRestauradaTest {

    private static final long ESPERA_MS = 20_000;
    private static final EnumSet<Stage> VIVAS = EnumSet.of(Stage.PRE_ON_CREATE, Stage.CREATED,
            Stage.STARTED, Stage.RESUMED, Stage.PAUSED, Stage.STOPPED, Stage.RESTARTED);

    private final Instrumentation instrumentacion = InstrumentationRegistry.getInstrumentation();
    private final List<Integer> fragmentsEnHomesCerradas = Collections.synchronizedList(new ArrayList<>());
    private final Application.ActivityLifecycleCallbacks observador = new Application.ActivityLifecycleCallbacks() {
        @Override public void onActivityDestroyed(@NonNull Activity actividad) {
            boolean esHome = actividad instanceof VendedorHomeActivity || actividad instanceof AdminHomeActivity;
            if (esHome && actividad.isFinishing()) {
                fragmentsEnHomesCerradas.add(((FragmentActivity) actividad).getSupportFragmentManager().getFragments().size());
            }
        }
        @Override public void onActivityCreated(@NonNull Activity a, @Nullable Bundle b) {}
        @Override public void onActivityStarted(@NonNull Activity a) {}
        @Override public void onActivityResumed(@NonNull Activity a) {}
        @Override public void onActivityPaused(@NonNull Activity a) {}
        @Override public void onActivityStopped(@NonNull Activity a) {}
        @Override public void onActivitySaveInstanceState(@NonNull Activity a, @NonNull Bundle b) {}
    };

    @BeforeClass
    public static void prepararUsuarios() throws Exception {
        BancoPruebas.preparar();
    }

    @Before
    public void base() throws Exception {
        BancoPruebas.reiniciar();
        aplicacion().registerActivityLifecycleCallbacks(observador);
    }

    @After
    public void limpiar() {
        instrumentacion.runOnMainSync(() -> {
            for (Activity actividad : vivas()) actividad.finish();
        });
        esperarHasta("cerrar pantallas", () -> enHiloPrincipal(SesionRestauradaTest::vivas).isEmpty());
        aplicacion().unregisterActivityLifecycleCallbacks(observador);
        SessionManager.getInstance().limpiarSesion();
        FirebaseAuth.getInstance().signOut();
    }

    @Test
    public void vendedorRecuperaSuSesionSinVerElAvisoDelCarrito() throws Exception {
        Activity anterior = entrarComo(vendedor1, CARRITO_1, VendedorHomeActivity.class);

        recrearSinSesion(anterior);

        Activity home = esperarPantalla(VendedorHomeActivity.class, anterior);
        SessionManager sesion = SessionManager.getInstance();
        assertEquals(vendedor1.uid, sesion.getUid());
        assertEquals("VENDEDOR", sesion.getRol());
        assertEquals(CARRITO_1, sesion.getCarritoActivoId());
        esperarHasta("mostrar Vender", () -> enHiloPrincipal(() -> home.findViewById(R.id.txt_sin_carrito)) != null);
        assertNotEquals(View.VISIBLE, (int) enHiloPrincipal(() -> home.findViewById(R.id.txt_sin_carrito).getVisibility()));
        comprobarQueLaHomeRestauradaNoCreoPantallas();
    }

    @Test
    public void adminRecuperaSuSesion() throws Exception {
        Activity anterior = entrarComo(admin, null, AdminHomeActivity.class);

        recrearSinSesion(anterior);

        esperarPantalla(AdminHomeActivity.class, anterior);
        assertEquals("ADMIN", SessionManager.getInstance().getRol());
        comprobarQueLaHomeRestauradaNoCreoPantallas();
    }

    @Test
    public void sinUsuarioVaAlLogin() throws Exception {
        Activity anterior = entrarComo(vendedor1, CARRITO_1, VendedorHomeActivity.class);
        FirebaseAuth.getInstance().signOut();

        recrearSinSesion(anterior);

        esperarPantalla(LoginActivity.class, anterior);
        assertFalse(SessionManager.getInstance().haySesionActiva());
    }

    @Test
    public void usuarioInactivoVaAlLoginYSeCierraSuSesion() throws Exception {
        Activity anterior = entrarComo(inactivo, CARRITO_1, VendedorHomeActivity.class);

        recrearSinSesion(anterior);

        esperarPantalla(LoginActivity.class, anterior);
        assertNull(FirebaseAuth.getInstance().getCurrentUser());
    }

    @Test
    public void sinRedRecuperaLaSesionConElPerfilGuardado() throws Exception {
        Activity anterior = entrarComo(vendedor1, CARRITO_1, VendedorHomeActivity.class);
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        // Las pruebas usan caché en memoria: sin una escucha activa, el perfil no se conserva
        ListenerRegistration escucha = db.collection("usuarios").document(vendedor1.uid)
                .addSnapshotListener((foto, error) -> {});
        EntornoEmulador.esperar(db.collection("usuarios").document(vendedor1.uid).get(Source.SERVER));
        EntornoEmulador.esperar(db.disableNetwork());
        try {
            recrearSinSesion(anterior);

            esperarPantalla(VendedorHomeActivity.class, anterior);
            assertEquals(CARRITO_1, SessionManager.getInstance().getCarritoActivoId());
        } finally {
            escucha.remove();
            EntornoEmulador.esperar(db.enableNetwork());
        }
    }

    @Test
    public void sinRedNiPerfilGuardadoVaAlLogin() throws Exception {
        Activity anterior = entrarComo(vendedor1, CARRITO_1, VendedorHomeActivity.class);
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        EntornoEmulador.esperar(db.disableNetwork());
        try {
            recrearSinSesion(anterior);

            esperarPantalla(LoginActivity.class, anterior);
            assertNull(FirebaseAuth.getInstance().getCurrentUser());
        } finally {
            EntornoEmulador.esperar(db.enableNetwork());
        }
    }

    // ---------------------------------------------------------------- apoyo

    private Activity entrarComo(Actor actor, String carritoId, Class<? extends Activity> home) throws Exception {
        BancoPruebas.iniciarSesionEnApp(actor);
        SessionManager.getInstance().iniciarSesion(actor.uid, actor.rol, actor.nombre, carritoId);
        Context contexto = instrumentacion.getTargetContext();
        contexto.startActivity(new Intent(contexto, RouterActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        return esperarPantalla(home, null);
    }

    /** Android destruye la Home cerrada después de abrir la siguiente: hay que esperar ese evento. */
    private void comprobarQueLaHomeRestauradaNoCreoPantallas() {
        esperarHasta("destruir la Home restaurada", () -> !fragmentsEnHomesCerradas.isEmpty());
        assertEquals(Collections.singletonList(0), new ArrayList<>(fragmentsEnHomesCerradas));
    }

    private void recrearSinSesion(Activity home) {
        instrumentacion.runOnMainSync(() -> {
            SessionManager.getInstance().limpiarSesion();
            home.recreate();
        });
    }

    private Application aplicacion() {
        return (Application) instrumentacion.getTargetContext().getApplicationContext();
    }

    private Activity esperarPantalla(Class<? extends Activity> pantalla, @Nullable Activity distintaDe) {
        AtomicReference<Activity> encontrada = new AtomicReference<>();
        esperarHasta("abrir " + pantalla.getSimpleName(), () -> {
            Activity actual = enHiloPrincipal(SesionRestauradaTest::actual);
            if (actual == null || actual == distintaDe || !pantalla.equals(actual.getClass())) return false;
            encontrada.set(actual);
            return true;
        });
        return encontrada.get();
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

    private static List<Activity> vivas() {
        List<Activity> actividades = new ArrayList<>();
        for (Stage etapa : VIVAS) {
            actividades.addAll(ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(etapa));
        }
        return actividades;
    }
}
