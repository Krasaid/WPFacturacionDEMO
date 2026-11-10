package com.nexbytes.wpfacturaciondemo.emulador;

import android.content.Context;
import android.util.Log;

import androidx.test.platform.app.InstrumentationRegistry;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.nexbytes.wpfacturaciondemo.util.FechaUtils;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/**
 * Usuarios y datos de prueba. El seed usa la API del emulador con "Bearer owner", que salta las
 * reglas y solo existe en el emulador. Todo lo demás pasa por los repositorios y las reglas.
 */
public final class BancoPruebas {

    public static final String CARRITO_1 = "cart_001";
    public static final String CARRITO_2 = "cart_002";
    public static final String TAG_REPORTE = "WP_REPORTE";
    public static final double PRECIO = 10.0;
    private static final String PIN = "654321";

    public static Actor admin;
    public static Actor vendedor1;
    public static Actor vendedor2;
    public static Actor inactivo;
    private static boolean listo;

    private BancoPruebas() {}

    /** Crea usuarios e inicia sesión una vez por proceso. */
    public static synchronized void preparar() throws Exception {
        EntornoEmulador.exigir();
        if (listo) return;
        pedir("DELETE", urlAuth("/emulator/v1/projects/" + EntornoEmulador.PROYECTO + "/accounts"), null);
        admin = crearActor("uid-admin", "Admin Prueba", "ADMIN");
        vendedor1 = crearActor("uid-vendedor1", "Vendedor Uno", "VENDEDOR");
        vendedor2 = crearActor("uid-vendedor2", "Vendedor Dos", "VENDEDOR");
        inactivo = crearActor("uid-inactivo", "Vendedor Inactivo", "VENDEDOR");
        EntornoEmulador.exigir(admin.firebase, vendedor1.firebase, vendedor2.firebase, inactivo.firebase);
        listo = true;
    }

    private static Actor crearActor(String uid, String nombre, String rol) throws Exception {
        String correo = uid + "@demo.invalid";
        JSONObject cuenta = new JSONObject().put("localId", uid).put("email", correo).put("password", PIN);
        pedir("POST", urlAuth("/identitytoolkit.googleapis.com/v1/projects/" + EntornoEmulador.PROYECTO + "/accounts"),
                cuenta.toString());
        Context contexto = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Actor actor = new Actor(uid, nombre, rol, EntornoEmulador.nuevoUsuario(contexto, uid));
        EntornoEmulador.exigirAuth(actor.firebase.auth);
        EntornoEmulador.esperar(actor.firebase.auth.signInWithEmailAndPassword(correo, PIN));
        EntornoEmulador.exigirTokenSinFirma(actor.firebase.auth);
        return actor;
    }

    /**
     * El mismo usuario que {@code base}, con sesión iniciada en otro FirebaseApp cuyo Firestore pasa
     * por el puente. Borrar su FirebaseApp al terminar.
     */
    static Actor porPuente(Actor base, PuenteFirestore puente) throws Exception {
        Context contexto = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Actor actor = new Actor(base.uid, base.nombre, base.rol,
                EntornoEmulador.nuevoUsuarioPorPuente(contexto, base.uid + "-puente-" + System.nanoTime(), puente));
        EntornoEmulador.exigirFirestore(actor.firebase.firestore);
        EntornoEmulador.exigirAuth(actor.firebase.auth);
        EntornoEmulador.esperar(actor.firebase.auth.signInWithEmailAndPassword(base.uid + "@demo.invalid", PIN));
        EntornoEmulador.exigirTokenSinFirma(actor.firebase.auth);
        return actor;
    }

    /** Inicia sesión en la instancia por defecto, la que usa la app al abrir sus pantallas. */
    public static void iniciarSesionEnApp(Actor actor) throws Exception {
        FirebaseAuth auth = FirebaseAuth.getInstance();
        EntornoEmulador.exigirFirestore(FirebaseFirestore.getInstance());
        EntornoEmulador.exigirAuth(auth);
        EntornoEmulador.esperar(auth.signInWithEmailAndPassword(actor.uid + "@demo.invalid", PIN));
        EntornoEmulador.exigirTokenSinFirma(auth);
    }

    /** Base vacía con usuarios y dos carritos. Vendedor 1 en el carrito 1, vendedor 2 en el 2. */
    public static void reiniciar() throws Exception {
        reiniciar(CARRITO_2);
    }

    public static void reiniciar(String carritoVendedor2) throws Exception {
        EntornoEmulador.exigir(admin.firebase, vendedor1.firebase, vendedor2.firebase, inactivo.firebase);
        pedir("DELETE", urlFirestore("/emulator/v1/projects/" + EntornoEmulador.PROYECTO
                + "/databases/(default)/documents"), null);
        usuario(admin, null, "ACTIVO");
        usuario(vendedor1, CARRITO_1, "ACTIVO");
        usuario(vendedor2, carritoVendedor2, "ACTIVO");
        usuario(inactivo, CARRITO_1, "INACTIVO");
        carrito(CARRITO_1, "Carrito Uno", "OPERATIVO");
        carrito(CARRITO_2, "Carrito Dos", "OPERATIVO");
    }

    private static void usuario(Actor actor, String carritoId, String estado) throws Exception {
        actor.usarCarrito(carritoId);
        Map<String, Object> datos = new HashMap<>();
        datos.put("nombre", actor.nombre);
        datos.put("rol", actor.rol);
        datos.put("estado", estado);
        datos.put("carrito_activo_id", carritoId);
        datos.put("debe_cambiar_pin", false);
        crear("usuarios", actor.uid, datos);
    }

    public static void carrito(String id, String nombre, String estado) throws Exception {
        Map<String, Object> datos = new HashMap<>();
        datos.put("nombre", nombre);
        datos.put("estado", estado);
        crear("carritos", id, datos);
    }

    public static void producto(String sku, String nombre, long stock) throws Exception {
        Map<String, Object> datos = new HashMap<>();
        datos.put("nombre", nombre);
        datos.put("precio_base", PRECIO);
        datos.put("precio_compra", PRECIO * 0.6);
        datos.put("descuento_max", 0L);
        datos.put("stock_almacen", stock);
        datos.put("activo", true);
        crear("inventario_maestro", sku, datos);
    }

    /**
     * Cambia un número en un documento sin pasar por la app ni por las reglas, como una edición a mano
     * en la consola: no deja movimiento en la bitácora. {@code ruta} es relativa a documents.
     */
    public static void cambiarSinMovimiento(String ruta, String campo, long valor) throws Exception {
        String base = "projects/" + EntornoEmulador.PROYECTO + "/databases/(default)/documents";
        JSONObject campos = new JSONObject().put(campo, new JSONObject().put("integerValue", String.valueOf(valor)));
        JSONObject escritura = new JSONObject()
                .put("update", new JSONObject().put("name", base + "/" + ruta).put("fields", campos))
                .put("updateMask", new JSONObject().put("fieldPaths", new JSONArray().put(campo)))
                .put("currentDocument", new JSONObject().put("exists", true));
        pedir("POST", urlFirestore("/v1/" + base + ":commit"),
                new JSONObject().put("writes", new JSONArray().put(escritura)).toString());
    }

    /** Venta de un día anterior para el vendedor indicado: la app no puede fechar una venta en el pasado. */
    public static void ventaDeOtroDia(String ventaId, Actor vendedor, String carritoId, Date dia) throws Exception {
        Map<String, Object> venta = new HashMap<>();
        venta.put("vendedor_id", vendedor.uid);
        venta.put("vendedor_nombre", vendedor.nombre);
        venta.put("carrito_id", carritoId);
        venta.put("fecha", FechaUtils.fechaISO(dia));
        venta.put("timestamp", dia);
        venta.put("total_ticket", 20.0);
        venta.put("ganancia_empresa_total", 20.0);
        venta.put("ganancia_vendedor_total", 0.0);
        venta.put("costo_total", 12.0);
        venta.put("impreso", false);
        venta.put("anulada", false);
        crear("ventas", ventaId, venta);
    }

    public static void crear(String coleccion, String id, Map<String, Object> campos) throws Exception {
        JSONObject cuerpo = new JSONObject().put("fields", campos(campos));
        pedir("POST", urlFirestore("/v1/projects/" + EntornoEmulador.PROYECTO
                + "/databases/(default)/documents/" + coleccion + "?documentId=" + id), cuerpo.toString());
    }

    private static JSONObject campos(Map<String, Object> mapa) throws JSONException {
        JSONObject salida = new JSONObject();
        for (Map.Entry<String, Object> entrada : mapa.entrySet()) {
            salida.put(entrada.getKey(), valor(entrada.getValue()));
        }
        return salida;
    }

    private static JSONObject valor(Object v) throws JSONException {
        if (v == null) return new JSONObject().put("nullValue", JSONObject.NULL);
        if (v instanceof String) return new JSONObject().put("stringValue", v);
        if (v instanceof Boolean) return new JSONObject().put("booleanValue", v);
        if (v instanceof Integer || v instanceof Long) return new JSONObject().put("integerValue", String.valueOf(v));
        if (v instanceof Double) return new JSONObject().put("doubleValue", v);
        if (v instanceof Date) {
            SimpleDateFormat iso = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
            iso.setTimeZone(TimeZone.getTimeZone("UTC"));
            return new JSONObject().put("timestampValue", iso.format((Date) v));
        }
        if (v instanceof List) {
            JSONArray valores = new JSONArray();
            for (Object o : (List<?>) v) valores.put(valor(o));
            return new JSONObject().put("arrayValue", new JSONObject().put("values", valores));
        }
        throw new IllegalArgumentException("Tipo no soportado: " + v.getClass());
    }

    private static String urlFirestore(String ruta) {
        return "http://" + EntornoEmulador.getHost() + ":" + EntornoEmulador.PUERTO_FIRESTORE + ruta;
    }

    private static String urlAuth(String ruta) {
        return "http://" + EntornoEmulador.getHost() + ":" + EntornoEmulador.PUERTO_AUTH + ruta;
    }

    private static void pedir(String metodo, String url, String cuerpo) throws IOException {
        HttpURLConnection conexion = (HttpURLConnection) new URL(url).openConnection();
        try {
            conexion.setRequestMethod(metodo);
            conexion.setConnectTimeout(5000);
            conexion.setReadTimeout(15000);
            conexion.setRequestProperty("Authorization", "Bearer owner");
            if (cuerpo != null) {
                conexion.setDoOutput(true);
                conexion.setRequestProperty("Content-Type", "application/json");
                try (OutputStream salida = conexion.getOutputStream()) {
                    salida.write(cuerpo.getBytes(StandardCharsets.UTF_8));
                }
            }
            int codigo = conexion.getResponseCode();
            if (codigo < 200 || codigo >= 300) {
                throw new IOException(metodo + " " + url + " respondió " + codigo);
            }
        } finally {
            conexion.disconnect();
        }
    }

    /** Fila de la tabla final: se recoge de logcat con el tag WP_REPORTE. */
    public static void reportar(String id, String esperado, String obtenido, String estado) {
        Log.i(TAG_REPORTE, id + " | " + esperado + " | " + obtenido + " | " + estado);
    }
}
