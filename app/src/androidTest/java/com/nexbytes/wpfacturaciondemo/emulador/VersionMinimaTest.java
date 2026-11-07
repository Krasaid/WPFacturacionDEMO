package com.nexbytes.wpfacturaciondemo.emulador;

import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.CARRITO_1;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.admin;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.vendedor1;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.widget.TextView;

import androidx.test.espresso.Espresso;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;

import com.google.android.gms.tasks.TaskCompletionSource;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.nexbytes.wpfacturaciondemo.BuildConfig;
import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.LoginActivity;
import com.nexbytes.wpfacturaciondemo.RouterActivity;
import com.nexbytes.wpfacturaciondemo.SessionManager;
import com.nexbytes.wpfacturaciondemo.vendedor.VendedorHomeActivity;
import com.nexbytes.wpfacturaciondemo.version.BloqueoVersionActivity;
import com.nexbytes.wpfacturaciondemo.version.VersionMinimaRepository;

import org.junit.After;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/** Lectura de configuracion/app contra el emulador y comportamiento de las pantallas reales. */
@RunWith(AndroidJUnit4.class)
public class VersionMinimaTest {

    private static final int VERSION = BuildConfig.VERSION_CODE;
    private static final long ESPERA_PANTALLA_MS = 20_000;
    private static final long PAUSA_SIN_BLOQUEO_MS = 3_000;
    private static final EnumSet<Stage> VIVAS = EnumSet.of(Stage.PRE_ON_CREATE, Stage.CREATED,
            Stage.STARTED, Stage.RESUMED, Stage.PAUSED, Stage.STOPPED, Stage.RESTARTED);

    private final Instrumentation instrumentacion = InstrumentationRegistry.getInstrumentation();

    @BeforeClass
    public static void prepararUsuarios() throws Exception {
        BancoPruebas.preparar();
    }

    @Before
    public void base() throws Exception {
        BancoPruebas.reiniciar();
        BancoPruebas.iniciarSesionEnApp(vendedor1);
        SessionManager.getInstance().iniciarSesion(vendedor1.uid, vendedor1.rol, vendedor1.nombre, CARRITO_1);
    }

    @After
    public void limpiar() {
        instrumentacion.runOnMainSync(() -> {
            for (Activity actividad : vivas()) actividad.finish();
        });
        esperarHasta("cerrar pantallas", () -> enHiloPrincipal(VersionMinimaTest::vivas).isEmpty());
        SessionManager.getInstance().limpiarSesion();
        FirebaseAuth.getInstance().signOut();
    }

    // ---------------------------------------------------------------- lectura

    @Test
    public void bloqueaSiLaMinimaEsMayor() throws Exception {
        publicar(VERSION + 1L);
        assertTrue(debeBloquear(vendedor1.firebase.firestore));
    }

    @Test
    public void noBloqueaSiLaMinimaEsIgual() throws Exception {
        publicar(VERSION);
        assertFalse(debeBloquear(vendedor1.firebase.firestore));
    }

    @Test
    public void noBloqueaSiNoExisteElDocumento() throws Exception {
        assertFalse(debeBloquear(vendedor1.firebase.firestore));
    }

    @Test
    public void noBloqueaSiElValorNoEsNumero() throws Exception {
        publicar("9999");
        assertFalse(debeBloquear(vendedor1.firebase.firestore));
    }

    @Test
    public void noBloqueaSinUsuario() throws Exception {
        publicar(VERSION + 1L);
        FirebaseAuth.getInstance().signOut();
        assertFalse(debeBloquear(FirebaseFirestore.getInstance()));
    }

    @Test
    public void sinRedNoBloqueaAunqueLaCacheDigaQueSi() throws Exception {
        FirebaseFirestore db = vendedor1.firebase.firestore;
        publicar(VERSION + 1L);
        assertTrue(debeBloquear(db));
        EntornoEmulador.esperar(db.disableNetwork());
        try {
            assertFalse(debeBloquear(db));
        } finally {
            EntornoEmulador.esperar(db.enableNetwork());
        }
    }

    // ---------------------------------------------------------------- pantallas

    @Test
    public void despuesDelLoginBloqueaYNoDejaNadaDetras() throws Exception {
        publicar(VERSION + 1L);
        abrirRouter();

        esperarPantalla(BloqueoVersionActivity.class);
        esperarHasta("cerrar las demás pantallas", () -> enHiloPrincipal(VersionMinimaTest::vivas).size() == 1);
        TextView texto = enHiloPrincipal(() -> vivas().get(0)).findViewById(R.id.text_bloqueo_version);
        assertEquals("Hay una nueva versión de la app. Pide al administrador que te la instale para seguir vendiendo.", texto.getText().toString());

        Espresso.pressBackUnconditionally();
        esperarHasta("cerrar la app con atrás", () -> enHiloPrincipal(VersionMinimaTest::vivas).isEmpty());
    }

    @Test
    public void conVersionVigenteEntraALaApp() throws Exception {
        publicar(VERSION);
        abrirRouter();

        esperarPantalla(VendedorHomeActivity.class);
        SystemClock.sleep(PAUSA_SIN_BLOQUEO_MS);
        assertEquals(VendedorHomeActivity.class, enHiloPrincipal(VersionMinimaTest::actual).getClass());
    }

    @Test
    public void alVolverAPrimerPlanoBloquea() throws Exception {
        abrirRouter();
        esperarPantalla(VendedorHomeActivity.class);

        shell("input keyevent KEYCODE_HOME");
        esperarHasta("pasar a segundo plano", () -> enHiloPrincipal(() -> ActivityLifecycleMonitorRegistry
                .getInstance().getActivitiesInStage(Stage.STOPPED).size()) > 0);
        publicar(VERSION + 1L);
        shell("am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n "
                + instrumentacion.getTargetContext().getPackageName() + "/" + LoginActivity.class.getName());

        esperarPantalla(BloqueoVersionActivity.class);
    }

    // ---------------------------------------------------------------- apoyo

    private void publicar(Object versionMinima) throws Exception {
        EntornoEmulador.esperar(admin.firebase.firestore.collection("configuracion").document("app")
                .set(Collections.singletonMap("version_minima", versionMinima)));
    }

    private static boolean debeBloquear(FirebaseFirestore db) throws Exception {
        TaskCompletionSource<Boolean> resultado = new TaskCompletionSource<>();
        new VersionMinimaRepository(db).debeBloquear(VERSION, resultado::setResult);
        return EntornoEmulador.esperar(resultado.getTask());
    }

    private void abrirRouter() {
        Context contexto = instrumentacion.getTargetContext();
        contexto.startActivity(new Intent(contexto, RouterActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
    }

    private void shell(String comando) throws Exception {
        try (ParcelFileDescriptor salida = instrumentacion.getUiAutomation().executeShellCommand(comando);
             ParcelFileDescriptor.AutoCloseInputStream lectura = new ParcelFileDescriptor.AutoCloseInputStream(salida)) {
            byte[] bufer = new byte[1024];
            while (lectura.read(bufer) != -1) {
                // Se consume hasta el final para saber que el comando terminó
            }
        }
    }

    private void esperarPantalla(Class<? extends Activity> pantalla) {
        esperarHasta("abrir " + pantalla.getSimpleName(), () -> {
            Activity actual = enHiloPrincipal(VersionMinimaTest::actual);
            return actual != null && pantalla.equals(actual.getClass());
        });
    }

    private void esperarHasta(String caso, java.util.function.BooleanSupplier condicion) {
        long limite = SystemClock.elapsedRealtime() + ESPERA_PANTALLA_MS;
        while (!condicion.getAsBoolean()) {
            assertTrue("No se logró " + caso, SystemClock.elapsedRealtime() < limite);
            SystemClock.sleep(100);
        }
    }

    private <T> T enHiloPrincipal(java.util.function.Supplier<T> lectura) {
        AtomicReference<T> valor = new AtomicReference<>();
        instrumentacion.runOnMainSync(() -> valor.set(lectura.get()));
        return valor.get();
    }

    /** Solo se llama en el hilo principal: el monitor de actividades lo exige. */
    private static Activity actual() {
        List<Activity> resumidas = new ArrayList<>(ActivityLifecycleMonitorRegistry.getInstance()
                .getActivitiesInStage(Stage.RESUMED));
        return resumidas.isEmpty() ? null : resumidas.get(0);
    }

    private static List<Activity> vivas() {
        List<Activity> actividades = new ArrayList<>();
        for (Stage etapa : VIVAS) {
            actividades.addAll(ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(etapa));
        }
        return actividades;
    }
}
