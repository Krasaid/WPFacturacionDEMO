package com.nexbytes.wpfacturaciondemo.emulador;

import android.content.Context;
import android.util.Base64;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreSettings;
import com.google.firebase.firestore.MemoryCacheSettings;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Set;

/**
 * Crea instancias de Firebase contra el emulador y comprueba que ninguna pueda llegar a producción.
 *
 * Protecciones de Firestore: proyecto demo-* y host local, leídos de la API pública del SDK.
 * Protecciones de Auth: el SDK no expone su host, así que se exige proyecto demo-* con clave
 * falsa y que la instancia haya pasado por {@link #configurar}. Una instancia desconocida se
 * rechaza sin tocar la red.
 */
public final class EntornoEmulador {

    public static final String PROYECTO = "demo-wpfacturacion";
    public static final int PUERTO_FIRESTORE = 8080;
    public static final int PUERTO_AUTH = 9099;
    private static final String HOST_POR_DEFECTO = "10.0.2.2";
    private static final String CLAVE_FALSA = "clave-falsa-solo-emulador";
    private static final String ID_APP_FALSO = "1:000000000000:android:0000000000000000";
    private static final int TIEMPO_RED_MS = 5000;

    private static final Set<String> HOSTS_PERMITIDOS =
            new HashSet<>(Arrays.asList("10.0.2.2", "127.0.0.1", "localhost"));

    /** Puertos locales de un {@link PuenteFirestore}, que solo reenvía al emulador de Firestore. */
    private static final Set<Integer> PUENTES = Collections.synchronizedSet(new HashSet<>());
    private static final String HOST_PUENTE = "127.0.0.1";

    /** Instancias de Auth a las que se les aplicó useEmulator. */
    private static final Set<FirebaseAuth> AUTH_EN_EMULADOR =
            Collections.synchronizedSet(Collections.newSetFromMap(new IdentityHashMap<>()));

    private static volatile String host = HOST_POR_DEFECTO;

    private EntornoEmulador() {}

    /** Firestore y Auth de un usuario simulado, sobre su propio FirebaseApp. */
    public static final class Instancias {
        public final FirebaseFirestore firestore;
        public final FirebaseAuth auth;

        Instancias(FirebaseFirestore firestore, FirebaseAuth auth) {
            this.firestore = firestore;
            this.auth = auth;
        }
    }

    public static String getHost() {
        return host;
    }

    public static FirebaseOptions opcionesDemo() {
        return new FirebaseOptions.Builder()
                .setProjectId(PROYECTO)
                .setApplicationId(ID_APP_FALSO)
                .setApiKey(CLAVE_FALSA)
                .build();
    }

    /** Lo llama EmuladorRunner antes de la primera prueba. */
    static void configurarInstanciaPorDefecto(Context contexto, String hostIndicado) {
        if (hostIndicado != null && !hostIndicado.isEmpty()) host = hostIndicado;
        if (!HOSTS_PERMITIDOS.contains(host)) {
            throw new EntornoInseguroException("Host de emulador no permitido: " + host);
        }
        // El default viene de google-services.json (producción): se reemplaza por completo
        FirebaseApp.getInstance().delete();
        FirebaseApp.initializeApp(contexto, opcionesDemo());
        configurar(FirebaseFirestore.getInstance(), FirebaseAuth.getInstance());
    }

    /** FirebaseApp propio para un usuario simulado, ya apuntando al emulador. */
    public static Instancias nuevoUsuario(Context contexto, String nombre) {
        FirebaseApp app = FirebaseApp.initializeApp(contexto, opcionesDemo(), nombre);
        FirebaseFirestore firestore = FirebaseFirestore.getInstance(app);
        FirebaseAuth auth = FirebaseAuth.getInstance(app);
        configurar(firestore, auth);
        return new Instancias(firestore, auth);
    }

    /** Como {@link #nuevoUsuario}, pero Firestore pasa por el puente indicado. */
    static Instancias nuevoUsuarioPorPuente(Context contexto, String nombre, PuenteFirestore puente) {
        FirebaseApp app = FirebaseApp.initializeApp(contexto, opcionesDemo(), nombre);
        FirebaseFirestore firestore = FirebaseFirestore.getInstance(app);
        FirebaseAuth auth = FirebaseAuth.getInstance(app);
        configurar(firestore, auth, HOST_PUENTE, puente.puerto());
        return new Instancias(firestore, auth);
    }

    static void registrarPuente(int puerto) {
        PUENTES.add(puerto);
    }

    static void quitarPuente(int puerto) {
        PUENTES.remove(puerto);
    }

    private static void configurar(FirebaseFirestore firestore, FirebaseAuth auth) {
        configurar(firestore, auth, host, PUERTO_FIRESTORE);
    }

    private static void configurar(FirebaseFirestore firestore, FirebaseAuth auth, String hostFirestore, int puertoFirestore) {
        firestore.setFirestoreSettings(new FirebaseFirestoreSettings.Builder()
                .setLocalCacheSettings(MemoryCacheSettings.newBuilder().build())
                .build());
        firestore.useEmulator(hostFirestore, puertoFirestore);
        auth.useEmulator(host, PUERTO_AUTH);
        AUTH_EN_EMULADOR.add(auth);
    }

    /**
     * Falla si la instancia por defecto o alguna de las indicadas no apunta al emulador, o si los
     * emuladores no responden. Llamarlo antes de cualquier operación.
     */
    public static void exigir(Instancias... usuarios) {
        exigirFirestore(FirebaseFirestore.getInstance());
        exigirAuth(FirebaseAuth.getInstance());
        for (Instancias usuario : usuarios) {
            exigirFirestore(usuario.firestore);
            exigirAuth(usuario.auth);
        }
        exigirEmuladoresVivos();
    }

    public static void exigirFirestore(FirebaseFirestore firestore) {
        exigirProyecto(firestore.getApp());
        String hostReal = firestore.getFirestoreSettings().getHost();
        int separador = hostReal.lastIndexOf(':');
        String nombre = separador > 0 ? hostReal.substring(0, separador) : hostReal;
        if (!HOSTS_PERMITIDOS.contains(nombre)) {
            throw new EntornoInseguroException("Firestore apunta a " + hostReal);
        }
        if (!hostReal.endsWith(":" + PUERTO_FIRESTORE) && !esPuente(nombre, hostReal.substring(separador + 1))) {
            throw new EntornoInseguroException("Firestore usa otro puerto: " + hostReal);
        }
        if (firestore.getFirestoreSettings().isSslEnabled()) {
            throw new EntornoInseguroException("Firestore usa SSL: no es el emulador");
        }
    }

    private static boolean esPuente(String nombre, String puerto) {
        try {
            return HOST_PUENTE.equals(nombre) && PUENTES.contains(Integer.parseInt(puerto));
        } catch (NumberFormatException e) {
            return false;
        }
    }

    public static void exigirAuth(FirebaseAuth auth) {
        exigirProyecto(auth.getApp());
        if (!CLAVE_FALSA.equals(auth.getApp().getOptions().getApiKey())) {
            throw new EntornoInseguroException("Auth usa una clave real");
        }
        if (!AUTH_EN_EMULADOR.contains(auth)) {
            throw new EntornoInseguroException("Auth no pasó por useEmulator: " + auth.getApp().getName());
        }
    }

    private static void exigirProyecto(FirebaseApp app) {
        String proyecto = app.getOptions().getProjectId();
        if (proyecto == null || !proyecto.startsWith("demo-")) {
            throw new EntornoInseguroException("Proyecto no demo en " + app.getName() + ": " + proyecto);
        }
    }

    private static void exigirEmuladoresVivos() {
        String auth = leer("http://" + host + ":" + PUERTO_AUTH + "/");
        if (!auth.contains("authEmulator")) {
            throw new EntornoInseguroException("El puerto " + PUERTO_AUTH + " no es el emulador de Auth");
        }
        String firestore = leer("http://" + host + ":" + PUERTO_FIRESTORE + "/");
        if (!firestore.startsWith("Ok")) {
            throw new EntornoInseguroException("El puerto " + PUERTO_FIRESTORE + " no es el emulador de Firestore");
        }
    }

    private static String leer(String url) {
        HttpURLConnection conexion = null;
        try {
            conexion = (HttpURLConnection) new URL(url).openConnection();
            conexion.setConnectTimeout(TIEMPO_RED_MS);
            conexion.setReadTimeout(TIEMPO_RED_MS);
            try (BufferedReader lector = new BufferedReader(
                    new InputStreamReader(conexion.getInputStream(), StandardCharsets.UTF_8))) {
                StringBuilder texto = new StringBuilder();
                String linea;
                while ((linea = lector.readLine()) != null) texto.append(linea);
                return texto.toString();
            }
        } catch (IOException e) {
            throw new EntornoInseguroException("Emulador no disponible en " + url + ": " + e);
        } finally {
            if (conexion != null) conexion.disconnect();
        }
    }

    /** Sonda sin efectos: un login inexistente solo puede responderlo un servidor Auth real o emulado. */
    public static Task<?> sondaAuth(FirebaseAuth auth) {
        exigirAuth(auth);
        return auth.signInWithEmailAndPassword("sonda-no-existe@demo.invalid", "sin-efecto");
    }

    /**
     * Llamar después de cada login. Los tokens del emulador no van firmados: uno firmado significa
     * que la sesión salió de un servidor real, así que se cierra y la prueba se aborta.
     */
    public static void exigirTokenSinFirma(FirebaseAuth auth) throws Exception {
        FirebaseUser usuario = auth.getCurrentUser();
        if (usuario == null) throw new EntornoInseguroException("Sin sesión tras el login");
        try {
            exigirCabeceraSinFirma(esperar(usuario.getIdToken(false)).getToken());
        } catch (EntornoInseguroException e) {
            auth.signOut();
            throw e;
        }
    }

    static void exigirCabeceraSinFirma(String token) {
        String[] partes = token != null ? token.split("\\.", -1) : new String[0];
        if (partes.length < 2) throw new EntornoInseguroException("Token sin formato JWT");
        String alg;
        try {
            byte[] cabecera = Base64.decode(partes[0], Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
            alg = new JSONObject(new String(cabecera, StandardCharsets.UTF_8)).optString("alg");
        } catch (JSONException | IllegalArgumentException e) {
            throw new EntornoInseguroException("Cabecera de token ilegible: " + e);
        }
        if (!"none".equals(alg)) {
            throw new EntornoInseguroException("Token firmado (alg=" + alg + "): habló con un servidor real");
        }
    }

    public static <T> T esperar(Task<T> tarea) throws Exception {
        return Tasks.await(tarea, 20, java.util.concurrent.TimeUnit.SECONDS);
    }
}
