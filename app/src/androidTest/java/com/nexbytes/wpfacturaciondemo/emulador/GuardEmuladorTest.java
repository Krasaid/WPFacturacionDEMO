package com.nexbytes.wpfacturaciondemo.emulador;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.util.Base64;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.firestore.FirebaseFirestore;
import com.nexbytes.wpfacturaciondemo.vendedor.VentasRepository;
import com.nexbytes.wpfacturaciondemo.SessionManager;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutionException;

/** Comprueba el guard. No escribe ningún dato: ni documentos ni usuarios. */
@RunWith(AndroidJUnit4.class)
public class GuardEmuladorTest {

    private static final String PROYECTO_PRODUCCION = "wpfacturacion-38e46";

    private final Context contexto =
            InstrumentationRegistry.getInstrumentation().getTargetContext();

    @Test
    public void laInstanciaPorDefectoNoEsProduccion() {
        FirebaseOptions opciones = FirebaseApp.getInstance().getOptions();
        assertEquals(EntornoEmulador.PROYECTO, opciones.getProjectId());
        assertNotEquals(PROYECTO_PRODUCCION, opciones.getProjectId());
        assertTrue(FirebaseFirestore.getInstance().getFirestoreSettings().getHost()
                .startsWith(EntornoEmulador.getHost() + ":"));
        assertFalse(FirebaseFirestore.getInstance().getFirestoreSettings().isSslEnabled());
    }

    @Test
    public void aceptaPorDefectoEInyectadasConEmuladoresVivos() {
        EntornoEmulador.exigir(EntornoEmulador.nuevoUsuario(contexto, "guard-a"),
                EntornoEmulador.nuevoUsuario(contexto, "guard-b"));
    }

    @Test
    public void elConstructorSinArgumentosUsaLaInstanciaProtegida() {
        // Un repositorio creado como en la app cae en el default, que ya no es producción
        new VentasRepository();
        EntornoEmulador.exigirFirestore(FirebaseFirestore.getInstance());
    }

    @Test
    public void lasSesionesSonIndependientesDelSingleton() {
        SessionManager aislada = SessionManager.nuevaInstancia();
        aislada.iniciarSesion("uid-prueba", "ADMIN", "Prueba", null, false);
        assertNotEquals(aislada, SessionManager.getInstance());
        assertFalse("uid-prueba".equals(SessionManager.getInstance().getUid()));
    }

    @Test
    public void rechazaFirestoreSinEmulador() {
        FirebaseApp app = FirebaseApp.initializeApp(contexto, EntornoEmulador.opcionesDemo(), "guard-sin-host");
        FirebaseFirestore firestore = FirebaseFirestore.getInstance(app);
        EntornoInseguroException e = assertThrows(EntornoInseguroException.class,
                () -> EntornoEmulador.exigirFirestore(firestore));
        assertTrue(e.getMessage(), e.getMessage().contains("googleapis"));
    }

    @Test
    public void rechazaElProyectoDeProduccion() {
        FirebaseOptions produccion = new FirebaseOptions.Builder()
                .setProjectId(PROYECTO_PRODUCCION)
                .setApplicationId("1:000000000000:android:0000000000000000")
                .setApiKey("clave-falsa-solo-emulador")
                .build();
        FirebaseApp app = FirebaseApp.initializeApp(contexto, produccion, "guard-produccion");
        assertThrows(EntornoInseguroException.class,
                () -> EntornoEmulador.exigirFirestore(FirebaseFirestore.getInstance(app)));
        assertThrows(EntornoInseguroException.class,
                () -> EntornoEmulador.exigirAuth(FirebaseAuth.getInstance(app)));
    }

    @Test
    public void rechazaAuthSinEmulador() {
        FirebaseApp app = FirebaseApp.initializeApp(contexto, EntornoEmulador.opcionesDemo(), "guard-sin-auth");
        FirebaseAuth auth = FirebaseAuth.getInstance(app);
        assertThrows(EntornoInseguroException.class, () -> EntornoEmulador.exigirAuth(auth));
        // La sonda tampoco sale a la red si la instancia no está registrada
        assertThrows(EntornoInseguroException.class, () -> EntornoEmulador.sondaAuth(auth));
    }

    @Test
    public void rechazaTokensFirmados() {
        String firmado = Base64.encodeToString("{\"alg\":\"RS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8),
                Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING) + ".e30.firma";
        String sinFirma = Base64.encodeToString("{\"alg\":\"none\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8),
                Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING) + ".e30.";
        EntornoEmulador.exigirCabeceraSinFirma(sinFirma);
        assertThrows(EntornoInseguroException.class, () -> EntornoEmulador.exigirCabeceraSinFirma(firmado));
        assertThrows(EntornoInseguroException.class, () -> EntornoEmulador.exigirCabeceraSinFirma("sin-puntos"));
        assertThrows(EntornoInseguroException.class, () -> EntornoEmulador.exigirCabeceraSinFirma(null));
    }

    @Test
    public void authLlegaAlEmuladorSinCrearUsuarios() throws Exception {
        FirebaseAuth auth = EntornoEmulador.nuevoUsuario(contexto, "guard-sonda").auth;
        ExecutionException e = assertThrows(ExecutionException.class,
                () -> EntornoEmulador.esperar(EntornoEmulador.sondaAuth(auth)));
        assertTrue(String.valueOf(e.getCause()), e.getCause() instanceof FirebaseAuthException);
        assertEquals(null, auth.getCurrentUser());
    }
}
